package com.im.service.service;

import com.im.common.dto.LoginRequest;
import com.im.common.dto.RegisterRequest;
import com.im.service.vo.LoginVO;

public interface IAuthService {

    LoginVO login(LoginRequest request);

    LoginVO register(RegisterRequest request);
}
