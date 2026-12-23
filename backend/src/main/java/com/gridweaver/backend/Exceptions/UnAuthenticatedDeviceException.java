package com.gridweaver.backend.Exceptions;

public class UnAuthenticatedDeviceException extends RuntimeException {
   public UnAuthenticatedDeviceException(String message){
            super(message);
    }
}
