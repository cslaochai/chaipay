package com.chaipay.auth.config;

import com.chaipay.auth.entity.SysPermission;
import com.chaipay.auth.repository.SysPermissionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 权限点自检：启动时把所有 {@code @PreAuthorize} 里写死的权限点，和 sys_permission 表对一遍。
 *
 * <p>权限点有两份来源：注解（哪个接口要什么权限）和表（哪条数据决定谁能调）。
 * 两份漏同步就是线上 403，而且用户只看到「没有权限」，看不出是漏铺了权限点。
 * 这里在启动阶段把差集打成一条 ERROR，省掉上线后逐个接口排查。
 */
@Component
@Order(50)
public class PermissionAnnotationChecker implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(PermissionAnnotationChecker.class);

    /** 只认 hasAuthority('xxx') 这一种写法，其余表达式（hasRole 等）本系统不用。 */
    private static final Pattern HAS_AUTHORITY = Pattern.compile("hasAuthority\\(\\s*'([^']+)'\\s*\\)");

    private final ApplicationContext context;
    private final SysPermissionRepository permissions;

    public PermissionAnnotationChecker(ApplicationContext context, SysPermissionRepository permissions) {
        this.context = context;
        this.permissions = permissions;
    }

    @Override
    public void run(String... args) {
        Set<String> used = new TreeSet<>();
        for (Object bean : context.getBeansWithAnnotation(RestController.class).values()) {
            Class<?> type = AopUtils.getTargetClass(bean);
            for (Method method : type.getDeclaredMethods()) {
                PreAuthorize annotation = AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);
                if (annotation == null) {
                    continue;
                }
                Matcher matcher = HAS_AUTHORITY.matcher(annotation.value());
                while (matcher.find()) {
                    used.add(matcher.group(1));
                }
            }
        }
        if (used.isEmpty()) {
            return;
        }

        Set<String> defined = new TreeSet<>();
        for (SysPermission permission : permissions.findAll()) {
            if (permission.getPermCode() != null) {
                defined.add(permission.getPermCode());
            }
        }
        if (defined.isEmpty()) {
            log.warn("权限点自检跳过：sys_permission 为空，先导入 docs/02-铺底基础数据/03-运营台账号与权限.sql");
            return;
        }

        Set<String> missing = new TreeSet<>(used);
        missing.removeAll(defined);
        if (missing.isEmpty()) {
            log.info("权限点自检通过：{} 个注解权限点全部在 sys_permission 中", used.size());
        } else {
            log.error("权限点自检失败：{} 个权限点写在 @PreAuthorize 上但 sys_permission 里没有，"
                    + "这些接口会返回 403 —— {}", missing.size(), missing);
        }
    }
}
