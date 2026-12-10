package com.chaipay.auth.controller;

import com.chaipay.auth.dto.AuthDtos;
import com.chaipay.auth.service.UserAdminService;
import com.chaipay.auth.vo.AuthVo;
import com.chaipay.common.ApiResult;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system/users")
public class SystemUserController {

    private final UserAdminService userAdminService;

    public SystemUserController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:user:view')")
    public ApiResult<List<AuthVo.UserVo>> list(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(userAdminService.list(keyword));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<AuthVo.UserVo> create(@Valid @RequestBody AuthDtos.UserUpsertRequest request) {
        return ApiResult.ok(userAdminService.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<AuthVo.UserVo> update(@PathVariable Long id,
                                           @Valid @RequestBody AuthDtos.UserUpsertRequest request) {
        return ApiResult.ok(userAdminService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody AuthDtos.StatusRequest request) {
        userAdminService.updateStatus(id, request.status());
        return ApiResult.ok();
    }

    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<Void> resetPassword(@PathVariable Long id,
                                         @Valid @RequestBody AuthDtos.PasswordResetRequest request) {
        userAdminService.resetPassword(id, request.password());
        return ApiResult.ok();
    }
}
