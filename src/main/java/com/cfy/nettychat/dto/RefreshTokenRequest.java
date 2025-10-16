package com.cfy.nettychat.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * Request payload carrying refresh token for rotation.
 */
@Getter
@Setter
public class RefreshTokenRequest {

    private String refreshToken;
}
