package com.skybook.users.presentation;

import com.skybook.shared.security.AuthenticatedUser;
import com.skybook.users.application.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {

    private final UserProfileService userProfileService;

    public UserController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    @GetMapping
    public UserProfileResponse getCurrentProfile(@AuthenticationPrincipal AuthenticatedUser user) {
        return UserProfileResponse.from(userProfileService.getProfile(user.userId()));
    }

    @PutMapping
    public UserProfileResponse updateCurrentProfile(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody UpdateProfileRequest request
    ) {
        return UserProfileResponse.from(
                userProfileService.updateProfile(user.userId(), request.fullName(), request.phone())
        );
    }
}
