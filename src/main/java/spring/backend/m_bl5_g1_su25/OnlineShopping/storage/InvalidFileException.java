package spring.backend.m_bl5_g1_su25.OnlineShopping.storage;

import spring.backend.m_bl5_g1_su25.OnlineShopping.common.exception.BusinessException;

public class InvalidFileException extends BusinessException {

    public InvalidFileException(String message) {
        super(message);
    }
}
