package com.developercareeros.api.identity.service;

public interface RequestThrottle {

    boolean allow(String key);
}
