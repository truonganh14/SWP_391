package com.dineaura.user;

import com.dineaura.common.ApiException;
import com.dineaura.user.dto.UpdateProfileRequest;
import com.dineaura.user.dto.UserResponse;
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
