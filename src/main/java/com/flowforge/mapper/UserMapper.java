package com.flowforge.mapper;

import com.flowforge.dto.response.UserResponse;
import com.flowforge.entity.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {
    public UserResponse toResponse(User u) {
        return UserResponse.builder().id(u.getId()).name(u.getName()).email(u.getEmail()).role(u.getRole())
                .createdAt(u.getCreatedAt()).updatedAt(u.getUpdatedAt()).build();
    }
}
