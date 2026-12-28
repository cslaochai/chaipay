package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.ClearingFile;

import java.util.List;
import java.util.Optional;

/** 清算文件仓储。 */
public interface ClearingFileRepository extends BaseRepository<ClearingFile> {

    /** 按文件号查（文件号与批次号同名）。 */
    default Optional<ClearingFile> findByFileNo(String fileNo) {
        return Optional.ofNullable(selectOne(Wrappers.<ClearingFile>lambdaQuery()
                .eq(ClearingFile::getFileNo, fileNo)));
    }

    /** 某清算日的全部文件。 */
    default List<ClearingFile> findByBizDate(java.time.LocalDate date) {
        return selectList(Wrappers.<ClearingFile>lambdaQuery()
                .eq(ClearingFile::getBizDate, date)
                .orderByAsc(ClearingFile::getId));
    }

    /** 最近文件，新的在前。 */
    default List<ClearingFile> listRecent(int limit) {
        return selectList(Wrappers.<ClearingFile>lambdaQuery()
                .orderByDesc(ClearingFile::getId)
                .last("LIMIT " + limit));
    }
}
