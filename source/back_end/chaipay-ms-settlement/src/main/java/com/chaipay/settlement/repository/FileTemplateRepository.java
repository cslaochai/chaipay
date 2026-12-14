package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.FileTemplate;

import java.util.List;
import java.util.Optional;

/**
 * 对账文件模板仓储。
 */
public interface FileTemplateRepository extends BaseRepository<FileTemplate> {

    /** 全部模板，新模板在前。 */
    default List<FileTemplate> findAllByOrderByIdDesc() {
        return selectList(Wrappers.<FileTemplate>lambdaQuery().orderByDesc(FileTemplate::getId));
    }

    /** 按模板号取。 */
    default Optional<FileTemplate> findByTemplateNo(String templateNo) {
        return Optional.ofNullable(selectOne(Wrappers.<FileTemplate>lambdaQuery()
                .eq(FileTemplate::getTemplateNo, templateNo)));
    }
}