package com.cfy.nettychat.exception;

/**
 * 业务异常，统一抛出后由全局异常处理器转换为友好响应。
 */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}

