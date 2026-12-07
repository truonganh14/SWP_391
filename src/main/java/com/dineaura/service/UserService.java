package com.dineaura.service;

import com.dineaura.dto.request.UpdateProfileRequest;
import com.dineaura.dto.response.UserResponse;
import com.dineaura.exception.ApiException;
import com.dineaura.model.User;
import com.dineaura.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;

    public User getById(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Khong tim thay nguoi dung."));
    }

    public UserResponse getProfile(String userId) {
        return UserResponse.from(getById(userId));
    }

    public UserResponse updateProfile(String userId, UpdateProfileRequest req) {
        User user = getById(userId);
        if (req.name() != null && !req.name().isBlank()) user.setName(req.name().trim());
        if (req.phone() != null) user.setPhone(req.phone().trim());
        if (req.avatar() != null) user.setAvatar(req.avatar().trim());
        return UserResponse.from(userRepository.save(user));
    }
}
