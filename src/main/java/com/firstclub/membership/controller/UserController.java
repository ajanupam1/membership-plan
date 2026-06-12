package com.firstclub.membership.controller;

import com.firstclub.membership.model.User;
import com.firstclub.membership.repository.UserRepository;
import com.firstclub.membership.dto.CreateUserRequest;
import com.firstclub.membership.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "Users", description = "Create and inspect users")
public class UserController {

    private final UserRepository userRepo;

    @PostMapping
    @Operation(summary = "Create a user", description = "Body: phone, cohort. Returns the new user id.")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        User saved = userRepo.save(User.builder()
                .phone(request.phone())
                .cohort(request.cohort())
                .build());
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(saved));
    }
}
