package spring.backend.m_bl5_g1_su25.OnlineShopping.OrderScreen.exception;

import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

public class InvalidOrderStateException extends BusinessException {
    public InvalidOrderStateException(String message) {
        super(message);
    }
}
