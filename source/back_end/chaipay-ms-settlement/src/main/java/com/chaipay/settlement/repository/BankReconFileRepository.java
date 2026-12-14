package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.BankReconFile;

import java.util.List;
import java.util.Optional;

/** 银行对账文件仓储。 */
public interface BankReconFileRepository extends BaseRepository<BankReconFile> {

    /** 按文件号查。 */
    default Optional<BankReconFile> findByFileNo(String fileNo) {
        return Optional.ofNullable(selectOne(Wrappers.<BankReconFile>lambdaQuery()
                .eq(BankReconFile::getFileNo, fileNo)));
    }

    /** 列表，新的在前。 */
    default List<BankReconFile> listRecent(int limit) {
        return selectList(Wrappers.<BankReconFile>lambdaQuery()
                .orderByDesc(BankReconFile::getId)
                .last("LIMIT " + limit));
    }
}