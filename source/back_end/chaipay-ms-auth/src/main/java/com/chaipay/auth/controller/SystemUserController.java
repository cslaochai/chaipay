package com.chaipay.auth.controller;

import com.chaipay.auth.dto.PasswordResetDTO;
import com.chaipay.auth.dto.StatusDTO;
import com.chaipay.auth.dto.UserUpsertDTO;
import com.chaipay.auth.service.UserAdminService;
import com.chaipay.auth.vo.UserVO;
import com.chaipay.common.base.ApiResult;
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
/**
 * 用户管理接口：查询、新增、修改、启停与重置密码。
 */
public class SystemUserController {

    private final UserAdminService userAdminService;

    public SystemUserController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    /**
     * 用户列表，支持账号 / 姓名模糊搜索。
     *
     * @param keyword 搜索关键词，可空
     * @return 用户列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('system:user:view')")
    public ApiResult<List<UserVO>> list(@RequestParam(required = false) String keyword) {
        return ApiResult.ok(userAdminService.list(keyword));
    }

    /**
     * 新增用户，需指定初始密码与角色。
     *
     * @param request 用户信息
     * @return 新建用户
     */
    @PostMapping
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<UserVO> create(@Valid @RequestBody UserUpsertDTO request) {
        return ApiResult.ok(userAdminService.create(request));
    }

    /**
     * 修改用户资料与角色。
     *
     * @param id      用户主键
     * @param request 用户信息
     * @return 更新后的用户
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<UserVO> update(@PathVariable Long id,
                                    @Valid @RequestBody UserUpsertDTO request) {
        return ApiResult.ok(userAdminService.update(id, request));
    }

    /**
     * 启用 / 停用用户，停用后无法登录。
     *
     * @param id      用户主键
     * @param request 目标状态
     * @return 空
     */
    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusDTO request) {
        userAdminService.updateStatus(id, request.status());
        return ApiResult.ok();
    }

    /**
     * 管理员重置用户密码。
     *
     * @param id      用户主键
     * @param request 新密码
     * @return 空
     */
    @PostMapping("/{id}/reset-password")
    @PreAuthorize("hasAuthority('system:user:edit')")
    public ApiResult<Void> resetPassword(@PathVariable Long id,
                                         @Valid @RequestBody PasswordResetDTO request) {
        userAdminService.resetPassword(id, request.password());
        return ApiResult.ok();
    }
}
