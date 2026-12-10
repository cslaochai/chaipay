package com.chaipay.auth.controller;

import com.chaipay.auth.dto.AuthDtos;
import com.chaipay.auth.service.RoleAdminService;
import com.chaipay.auth.vo.AuthVo;
import com.chaipay.common.ApiResult;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/system/roles")
public class SystemRoleController {

    private final RoleAdminService roleAdminService;

    public SystemRoleController(RoleAdminService roleAdminService) {
        this.roleAdminService = roleAdminService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('system:role:view')")
    public ApiResult<List<AuthVo.RoleVo>> list() {
        return ApiResult.ok(roleAdminService.list());
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('system:role:view')")
    public ApiResult<List<AuthVo.PermissionVo>> permissions() {
        return ApiResult.ok(roleAdminService.permissions());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('system:role:edit')")
    public ApiResult<AuthVo.RoleVo> create(@Valid @RequestBody AuthDtos.RoleUpsertRequest request) {
        return ApiResult.ok(roleAdminService.create(request));
    }

    @PutMapping("/{roleCode}")
    @PreAuthorize("hasAuthority('system:role:edit')")
    public ApiResult<AuthVo.RoleVo> update(@PathVariable String roleCode,
                                           @Valid @RequestBody AuthDtos.RoleUpsertRequest request) {
        return ApiResult.ok(roleAdminService.update(roleCode, request));
    }

    @PutMapping("/{roleCode}/permissions")
    @PreAuthorize("hasAuthority('system:role:edit')")
    public ApiResult<Void> savePermissions(@PathVariable String roleCode,
                                           @Valid @RequestBody AuthDtos.RolePermRequest request) {
        roleAdminService.savePermissions(roleCode, request.permCodes());
        return ApiResult.ok();
    }
}
