package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.BankReconDiff;

import java.util.List;

/** 银行对账差异仓储。 */
public interface BankReconDiffRepository extends BaseRepository<BankReconDiff> {

    /** 某份文件的差异。 */
    default List<BankReconDiff> listByFile(String fileNo) {
        return selectList(Wrappers.<BankReconDiff>lambdaQuery()
                .eq(BankReconDiff::getFileNo, fileNo)
                .orderByAsc(BankReconDiff::getId));
    }

    /** 全部未处理差异。 */
    default List<BankReconDiff> listOpen() {
        return selectList(Wrappers.<BankReconDiff>lambdaQuery()
                .eq(BankReconDiff::getStatus, "OPEN")
                .orderByDesc(BankReconDiff::getId));
    }

    /** 重跑前清掉旧差异。 */
    default int deleteByFile(String fileNo) {
        return delete(Wrappers.<BankReconDiff>lambdaQuery().eq(BankReconDiff::getFileNo, fileNo));
    }
}