package com.chaipay.auth.controller;

import com.chaipay.auth.dto.RolePermDTO;
import com.chaipay.auth.dto.RoleUpsertDTO;
import com.chaipay.auth.service.RoleAdminService;
import com.chaipay.auth.vo.PermissionVO;
import com.chaipay.auth.vo.RoleVO;
import com.chaipay.common.base.ApiResult;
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
/**
 * 角色与权限管理接口：维护角色、查看权限点、给角色分配权限。
 */
public class SystemRoleController {

    private final RoleAdminService roleAdminService;

    public SystemRoleController(RoleAdminService roleAdminService) {
        this.roleAdminService = roleAdminService;
    }

    /**
     * 角色列表，含每个角色已分配的权限数。
     *
     * @return 角色列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system:role:view')")
    public ApiResult<List<RoleVO>> list() {
        return ApiResult.ok(roleAdminService.list());
    }

    /**
     * 全部权限点，供角色授权时勾选。
     *
     * @return 权限列表
     */
    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('system:role:view')")
    public ApiResult<List<PermissionVO>> permissions() {
        return ApiResult.ok(roleAdminService.permissions());
    }

    /**
     * 新建角色。
     *
     * @param request 角色信息
     * @return 新建角色
     */
    @PostMapping
    @PreAuthorize("hasAuthority('system:role:edit')")
    public ApiResult<RoleVO> create(@Valid @RequestBody RoleUpsertDTO request) {
        return ApiResult.ok(roleAdminService.create(request));
    }

    /**
     * 修改角色信息。
     *
     * @param roleCode 角色编码
     * @param request  角色信息
     * @return 更新后的角色
     */
    @PutMapping("/{roleCode}")
    @PreAuthorize("hasAuthority('system:role:edit')")
    public ApiResult<RoleVO> update(@PathVariable String roleCode,
                                    @Valid @RequestBody RoleUpsertDTO request) {
        return ApiResult.ok(roleAdminService.update(roleCode, request));
    }

    /**
     * 保存角色权限：按传入的权限码全量覆盖。
     *
     * @param roleCode 角色编码
     * @param request  权限码集合
     * @return 空
     */
    @PutMapping("/{roleCode}/permissions")
    @PreAuthorize("hasAuthority('system:role:edit')")
    public ApiResult<Void> savePermissions(@PathVariable String roleCode,
                                           @Valid @RequestBody RolePermDTO request) {
        roleAdminService.savePermissions(roleCode, request.permCodes());
        return ApiResult.ok();
    }
}
