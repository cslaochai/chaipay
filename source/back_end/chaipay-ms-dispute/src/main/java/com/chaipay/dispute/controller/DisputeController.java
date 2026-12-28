package com.chaipay.dispute.controller;

import com.chaipay.common.base.ApiResult;
import com.chaipay.dispute.dto.DisputeEvidenceDTO;
import com.chaipay.dispute.entity.Dispute;
import com.chaipay.dispute.service.DisputeService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * 拒付管理接口：开案、列表、举证、裁决登记、接受拒付。
 */
@Validated
@RestController
@RequestMapping("/api/disputes")
public class DisputeController {

    private final DisputeService service;

    public DisputeController(DisputeService service) {
        this.service = service;
    }

    /**
     * 开立拒付案件：资金当场从商户待结算扣回；带银行单号时幂等、同名不同号可开二次拒付关联案。
     *
     * @param intentNo   支付意图号
     * @param reasonCode 卡组织原因码，可空
     * @param bankRefNo  银行/卡组织拒付单号，可空
     * @return 新建或已存在的案件
     */
    @PostMapping
    @PreAuthorize("hasAuthority('dispute:operate')")
    public ApiResult<Dispute> open(@RequestParam @NotBlank(message = "支付单号不能为空") String intentNo,
                                   @RequestParam(required = false) String reasonCode,
                                   @RequestParam(required = false) String bankRefNo) {
        return ApiResult.ok(service.open(intentNo, reasonCode, bankRefNo));
    }

    /**
     * 按银行/卡组织拒付单号查平台案件，返回平台侧状态（单号互通）。
     *
     * @param bankRefNo 银行拒付单号
     * @return 平台案件列表
     */
    @GetMapping("/by-bank-ref")
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<List<Dispute>> byBankRef(@RequestParam @NotBlank(message = "银行单号不能为空") String bankRefNo) {
        return ApiResult.ok(service.findByBankRef(bankRefNo));
    }

    /**
     * 拒付案件列表，新案件排前面。
     *
     * @return 案件列表
     */
    @GetMapping
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<List<Dispute>> list() {
        return ApiResult.ok(service.list());
    }

    /**
     * 拒付案件分页：服务端切页，total 是库里真实案件数。
     *
     * @param status   状态，可空
     * @param keyword  案件号/支付单号/商户号，可空
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @return 分页结果
     */
    @GetMapping("/page")
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<com.chaipay.common.base.PageResult<Dispute>> page(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize) {
        return ApiResult.ok(service.page(status, keyword, pageNum, pageSize));
    }

    /**
     * 提交举证材料：说明与材料凭证一起落表，且不覆盖银行单号前缀。
     *
     * @param disputeNo 案件号
     * @param request   举证说明与材料，可空
     * @return 更新后的案件
     */
    @PostMapping("/{disputeNo}/evidence")
    @PreAuthorize("hasAuthority('dispute:operate')")
    public ApiResult<Dispute> evidence(@PathVariable String disputeNo,
                                       @Valid @RequestBody(required = false) DisputeEvidenceDTO request) {
        if (request == null) {
            return ApiResult.ok(service.submitEvidence(disputeNo, null));
        }
        return ApiResult.ok(service.submitEvidence(disputeNo, request.note(), request.docType(), request.fileUrl()));
    }

    /** 某案件的举证材料列表。 */
    @GetMapping("/{disputeNo}/documents")
    @PreAuthorize("hasAuthority('dispute:view')")
    public ApiResult<List<com.chaipay.dispute.entity.ChargebackDocument>> documents(@PathVariable String disputeNo) {
        return ApiResult.ok(service.documentsOf(disputeNo));
    }

    /**
     * 登记裁决结果。
     *
     * @param disputeNo 案件号
     * @param won       true 判赢，false 判负
     * @return 更新后的案件
     */
    @PostMapping("/{disputeNo}/resolve")
    @PreAuthorize("hasAuthority('dispute:arbitrate')")
    public ApiResult<Dispute> resolve(@PathVariable String disputeNo, @RequestParam boolean won) {
        return ApiResult.ok(service.resolve(disputeNo, won));
    }

    /**
     * 接受拒付，放弃申诉。
     *
     * @param disputeNo 案件号
     * @return 更新后的案件
     */
    @PostMapping("/{disputeNo}/accept")
    @PreAuthorize("hasAuthority('dispute:arbitrate')")
    public ApiResult<Dispute> accept(@PathVariable String disputeNo) {
        return ApiResult.ok(service.accept(disputeNo));
    }
}