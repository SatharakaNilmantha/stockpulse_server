package com.inventoryservice.inventoryservice.exception;

public class NotFoundException extends RuntimeException{
    public NotFoundException(String message){

        super(message);
    }
}
