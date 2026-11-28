package com.userservice.userservice.exception;


public class DuplicateException extends RuntimeException{

    public DuplicateException(String message){
        super(message);
    }
}
