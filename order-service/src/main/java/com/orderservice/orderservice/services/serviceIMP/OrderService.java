package com.orderservice.orderservice.services.serviceIMP;

import com.orderservice.orderservice.dto.OrderDto;
import com.orderservice.orderservice.dto.ReserveRequest;
import com.orderservice.orderservice.entity.Order;
import com.orderservice.orderservice.entity.OrderItem;
import com.orderservice.orderservice.entity.OutboxEvent;
import com.orderservice.orderservice.exception.NotFoundException;
import com.orderservice.orderservice.exception.ServiceCommunicationException;
import com.orderservice.orderservice.repository.OrderRepository;
import com.orderservice.orderservice.repository.OutboxRepository;
import com.orderservice.orderservice.services.OrderServices;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.modelmapper.ModelMapper;
import org.modelmapper.TypeToken;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class OrderService implements OrderServices {

    // Max time to wait for an inventory call (so a hanging service cannot block the order forever)
    private static final Duration INVENTORY_TIMEOUT = Duration.ofSeconds(10);

    // Used to turn the outbox payload into real JSON (the DB column is of type JSON)
    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    private  WebClient inventoryWebClient;
    @Autowired
    private  OrderRepository orderRepository;

    @Autowired
    private  OutboxRepository outboxRepository;

    @Autowired
    private ModelMapper modelMapper;



    @Override
    @Transactional
    public String addOrder(OrderDto orderDto, Long buyerId) {

        String orderNumber = "ORD-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + (1000 + new Random().nextInt(9000));

        // 1. Map basic Order fields
        Order order = new Order();
        order.setOrderNumber(orderNumber);
        order.setBuyerId(buyerId);
        order.setStatus(Order.OrderStatus.PENDING);
        order.setShippingAddress(orderDto.getShippingAddress());
        order.setNotes(orderDto.getNotes());
        order.setTotalAmount(BigDecimal.ZERO);

        List<ReserveRequest.Item> reserveItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;

        for (OrderDto.Item itemDto : orderDto.getItems()) {
            // 2. Call Inventory Service to get Product Details
            Map<String, Object> productResponse;
            try {
                productResponse = inventoryWebClient.get()
                        .uri(uriBuilder -> uriBuilder.path("/api/products/{id}").build(itemDto.getProductId()))
                        .retrieve()
                        .bodyToMono(Map.class)
                        .block(INVENTORY_TIMEOUT);

            } catch (WebClientResponseException.NotFound e) {
                throw new NotFoundException("Product with ID '" + itemDto.getProductId() + "' not found in inventory.");
            } catch (WebClientResponseException e) {
                // Inventory/gateway answered, but with an error (e.g. 401 no token, 403, 500) - show the real status
                throw new ServiceCommunicationException(
                        "Inventory service returned " + e.getRawStatusCode() + " " + e.getStatusText(), e);
            } catch (Exception e) {
                // No answer at all (service down / not found in Eureka / connection refused)
                throw new ServiceCommunicationException(
                        "Inventory service is unavailable: " + e.getMessage(), e);
            }

            if (productResponse == null) {
                throw new NotFoundException("Product response is empty for ID: " + itemDto.getProductId());
            }

            // 3. Extract data for Snapshot
            String productName = (String) productResponse.get("name");
            BigDecimal price = new BigDecimal(productResponse.get("price").toString());
            BigDecimal subtotal = price.multiply(new BigDecimal(itemDto.getQuantity()));

            // 4. Build the OrderItem manually.
            // NOTE: do NOT use modelMapper.map(itemDto, OrderItem.class) here. ModelMapper's default matching
            // copies itemDto.productId into OrderItem.id, so Hibernate sees a NEW item with an id already set
            // and fails with "detached entity passed to persist: OrderItem".
            OrderItem orderItem = new OrderItem();
            orderItem.setProductId(itemDto.getProductId());
            orderItem.setQuantity(itemDto.getQuantity());

            // Snapshot data and Order link
            orderItem.setOrder(order);
            orderItem.setProductName(productName);
            orderItem.setUnitPrice(price);
            orderItem.setSubtotal(subtotal);

            order.getItems().add(orderItem);
            totalAmount = totalAmount.add(subtotal);

            // 5. Use ModelMapper to map OrderDto.Item -> ReserveRequest.Item
            ReserveRequest.Item reserveItem = modelMapper.map(itemDto, ReserveRequest.Item.class);
            reserveItems.add(reserveItem);
        }

        order.setTotalAmount(totalAmount);


        // 6. Call Inventory to Reserve Stock
        try {
            // Create ReserveRequest and send to Inventory Service
            ReserveRequest reserveRequest = new ReserveRequest();

            // Set the values (since orderId isn't in the items list, we set it manually)
            reserveRequest.setOrderId(orderNumber);
            reserveRequest.setItems(reserveItems); // List mapped earlier via ModelMapper

            inventoryWebClient.post()
                    .uri("/api/inventory/reserve") // Ensure the path matches Inventory controller
                    .bodyValue(reserveRequest)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(INVENTORY_TIMEOUT);

            order.setStatus(Order.OrderStatus.CONFIRMED);

        } catch (WebClientResponseException e) {
            // Inventory answered with an error. 400 = business problem (e.g. insufficient stock):
            // show its message to the client. Nothing is saved: the exception rolls the transaction back.
            int status = e.getRawStatusCode();
            String reason = e.getResponseBodyAsString();
            if (status == 400 || status == 404 || status == 409) {
                throw new IllegalArgumentException(reason == null || reason.isBlank() ? "Could not reserve stock" : reason);
            }
            // 500 / 401 / 503 ... -> include the response body, it contains the real reason from inventory
            throw new ServiceCommunicationException(
                    "Failed to reserve stock: inventory returned " + status + " " + reason, e);
        } catch (Exception e) {
            throw new ServiceCommunicationException("Failed to reserve stock: " + e.getMessage(), e);
        }
        // 7. Save Order
        Order savedOrder = orderRepository.save(order);

        // 8. Save Outbox Event
        createOutboxEvent(savedOrder, "ORDER_PLACED");

        return "Order placed successfully. Order Number: " + orderNumber;
    }

    @Override
    public List<OrderDto> getMyOrders(Long buyerId) {

        List<Order> orders = orderRepository.findByBuyerIdOrderByCreatedAtDesc(buyerId);

        // Map the entire List directly using TypeToken
        return modelMapper.map(orders, new TypeToken<List<OrderDto>>() {}.getType());
    }

    @Override
    public List<OrderDto> getAllOrders() {

        List<Order> orders = orderRepository.findAll();

        // Map the entire List directly using TypeToken
        return modelMapper.map(orders, new TypeToken<List<OrderDto>>() {}.getType());
    }

    @Override
    public OrderDto getOrderById(long id, Long userId, boolean isAdmin) {

        Order order = orderRepository.getOrderById(id);

        if (order == null) {
            throw new NotFoundException("Order not found with id : " + id);
        }

        if (!isAdmin && !order.getBuyerId().equals(userId)) {
            throw new RuntimeException("Unauthorized to view this order");
        }

        // Map directly using ModelMapper
        OrderDto orderDto = modelMapper.map(order, OrderDto.class);

        // Map the items list if it's not null
        if (order.getItems() != null) {
            orderDto.setItems(modelMapper.map(order.getItems(), new TypeToken<List<OrderDto.Item>>() {}.getType()));
        }

        return orderDto;
    }

    @Override
    @Transactional
    public String cancelOrder(long id, Long buyerId) {
        Order order = orderRepository.getOrderById(id);

        if (order == null) {
            throw new NotFoundException("Order not found with id : " + id);
        }

        if (!order.getBuyerId().equals(buyerId)) {
            throw new RuntimeException("Unauthorized");
        }
        if (order.getStatus() == Order.OrderStatus.CANCELLED || order.getStatus() == Order.OrderStatus.DELIVERED) {
            throw new RuntimeException("Cannot cancel order in status: " + order.getStatus());
        }

        // 1. Use ModelMapper to map List<OrderItem> to List<ReserveRequest.Item>
        List<ReserveRequest.Item> items = modelMapper.map(order.getItems(), new TypeToken<List<ReserveRequest.Item>>() {}.getType());

        try {
            // Use ModelMapper to map the base request
            ReserveRequest reserveRequest = new ReserveRequest();

            // Set the values
            reserveRequest.setOrderId(order.getOrderNumber());
            reserveRequest.setItems(items);

            inventoryWebClient.post()
                    .uri("/api/inventory/release") // Make sure to include /api
                    .bodyValue(reserveRequest)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(INVENTORY_TIMEOUT);

        } catch (Exception e) {
            throw new ServiceCommunicationException("Failed to release stock via Inventory Service: " + e.getMessage(), e);
        }

        // 2. Update Status & Save
        order.setStatus(Order.OrderStatus.CANCELLED);
        Order savedOrder = orderRepository.save(order);

        // 3. Outbox Event
        createOutboxEvent(savedOrder, "ORDER_CANCELLED");

        return "Order cancelled successfully";
    }

    @Override
    @Transactional
    public String updateOrderStatus(long id, String newStatus) {

        Order order = orderRepository.getOrderById(id);

        if (order == null) {
            throw new NotFoundException("Order not found with id : " + id);
        }

        order.setStatus(Order.OrderStatus.valueOf(newStatus.toUpperCase()));

        // If admin marks as DELIVERED, confirm the stock permanently
        if (order.getStatus() == Order.OrderStatus.DELIVERED) {

            // Convert Order Items to ReserveRequest.Items using ModelMapper
            List<ReserveRequest.Item> items = modelMapper.map(order.getItems(), new TypeToken<List<ReserveRequest.Item>>() {}.getType());

            // Create ReserveRequest and send to Inventory Service
            ReserveRequest reserveRequest = new ReserveRequest();
            reserveRequest.setOrderId(order.getOrderNumber());
            reserveRequest.setItems(items);

            try {
                inventoryWebClient.post()
                        .uri("/api/inventory/confirm") // Added /api to match your inventory controller
                        .bodyValue(reserveRequest)
                        .retrieve()
                        .bodyToMono(String.class)
                        .block(INVENTORY_TIMEOUT);

            } catch (Exception e) {
                throw new ServiceCommunicationException("Failed to confirm stock via Inventory Service: " + e.getMessage(), e);
            }
        }

        Order savedOrder = orderRepository.save(order);
        createOutboxEvent(savedOrder, "ORDER_STATUS_UPDATED");
        return "Order status updated to " + newStatus;
    }

    private void createOutboxEvent(Order order, String eventType) {
        try {
            Map<String, Object> payload = new HashMap<>();
            payload.put("orderId", order.getId());
            payload.put("orderNumber", order.getOrderNumber());
            payload.put("buyerId", order.getBuyerId());
            payload.put("status", order.getStatus().name());

            // The buyer's e-mail is known only when the buyer himself triggers the event (place / cancel):
            // the gateway sends it as X-User-Email and SecurityConfig stores it as the principal name.
            // (For manager actions such as ORDER_STATUS_UPDATED the logged-in user is the manager, so it is skipped.)
            if ("ORDER_PLACED".equals(eventType) || "ORDER_CANCELLED".equals(eventType)) {
                org.springframework.security.core.Authentication auth =
                        org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                if (auth != null && auth.getName() != null) {
                    payload.put("buyerEmail", auth.getName());
                }
            }

            OutboxEvent event = OutboxEvent.builder()
                    .aggregateType("Order")
                    .aggregateId(order.getId())
                    .eventType(eventType)
                    // Real JSON, e.g. {"orderId":2,...}. Map.toString() gives {orderId=2, ...} which MySQL rejects as invalid JSON.
                    .payload(JSON.writeValueAsString(payload))
                    .status(OutboxEvent.OutboxStatus.PENDING)
                    .build();
            outboxRepository.save(event);
        } catch (Exception e) {
            throw new RuntimeException("Failed to save outbox event: " + e.getMessage(), e);
        }
    }

}