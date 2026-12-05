package com.dineaura.user;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.user.dto.UpdateProfileRequest;
import com.dineaura.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;
    private final TenantService tenants;
    private final MongoTemplate mongo;

    public UserResponse getProfile() {
        return UserResponse.from(userRepository.findById(tenants.getCurrentUserId())
                .orElseThrow(UserService::userNotFound));
    }

    public UserResponse updateProfile(UpdateProfileRequest req) {
        String userId = tenants.getCurrentUserId();
        Update update = new Update().currentDate("updatedAt");
        if (req.name() != null && !req.name().isBlank()) update.set("name", req.name().trim());
        if (req.phone() != null) update.set("phone", req.phone().trim());
        if (req.avatar() != null) update.set("avatar", req.avatar().trim());
        // Field-level update preserves authorization assignments changed concurrently.
        User user = mongo.findAndModify(query(where("id").is(userId)), update,
                FindAndModifyOptions.options().returnNew(true), User.class);
        if (user == null) {
            throw userNotFound();
        }
        return UserResponse.from(user);
    }

    private static ApiException userNotFound() {
        return ApiException.notFound("USER_NOT_FOUND", "Khong tim thay nguoi dung.");
    }
}
