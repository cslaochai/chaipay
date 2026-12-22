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
     * 开立拒付案件：资金当场从商户待结算扣回。
     *
     * @param intentNo   支付意图号
     * @param reasonCode 卡组织原因码，可空
     * @return 新建的案件
     */
    @PostMapping
    @PreAuthorize("hasAuthority('dispute:operate')")
    public ApiResult<Dispute> open(@RequestParam @NotBlank(message = "支付单号不能为空") String intentNo,
                                   @RequestParam(required = false) String reasonCode) {
        return ApiResult.ok(service.open(intentNo, reasonCode));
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
     * 提交举证材料。
     *
     * @param disputeNo 案件号
     * @param request   举证说明，可空
     * @return 更新后的案件
     */
    @PostMapping("/{disputeNo}/evidence")
    @PreAuthorize("hasAuthority('dispute:operate')")
    public ApiResult<Dispute> evidence(@PathVariable String disputeNo,
                                       @Valid @RequestBody(required = false) DisputeEvidenceDTO request) {
        return ApiResult.ok(service.submitEvidence(disputeNo, request == null ? null : request.note()));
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