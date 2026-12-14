package com.chaipay.settlement.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import com.chaipay.settlement.entity.BankReconLine;

import java.util.List;

/** 银行对账明细仓储。 */
public interface BankReconLineRepository extends BaseRepository<BankReconLine> {

    /** 某份文件的全部明细，按序号。 */
    default List<BankReconLine> listByFile(String fileNo) {
        return selectList(Wrappers.<BankReconLine>lambdaQuery()
                .eq(BankReconLine::getFileNo, fileNo)
                .orderByAsc(BankReconLine::getSeq));
    }

    /** 重跑前清掉旧明细。 */
    default int deleteByFile(String fileNo) {
        return delete(Wrappers.<BankReconLine>lambdaQuery().eq(BankReconLine::getFileNo, fileNo));
    }
}