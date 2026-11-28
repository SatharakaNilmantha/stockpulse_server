package com.orderservice.orderservice.exception;


public class DuplicateException extends RuntimeException{

    public DuplicateException(String message){
        super(message);
    }
}
