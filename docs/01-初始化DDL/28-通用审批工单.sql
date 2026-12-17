-- ----------------------------
-- approval_ticket  审批工单  双人复核的统一入口
-- 不引流程引擎：工单自己就是状态机，WAIT_APPROVAL → APPROVED / REJECTED。
-- 审批通过才由对应执行器去动业务单据，审批与执行分离。
-- ----------------------------
CREATE TABLE `approval_ticket` (
  `id` bigint NOT NULL COMMENT '主键（雪花ID）',
  `ticket_no` varchar(40) NOT NULL COMMENT '工单号',
  `biz_type` varchar(32) NOT NULL COMMENT '业务类型：RESERVE_RELEASE 保证金释放/MERCHANT_FREEZE 商户冻结/MERCHANT_UNFREEZE 商户解冻',
  `biz_no` varchar(64) NOT NULL COMMENT '业务单号：暂扣号或商户号',
  `title` varchar(200) DEFAULT NULL COMMENT '标题，列表展示用',
  `amount_minor` bigint DEFAULT NULL COMMENT '涉及金额（分）',
  `currency` varchar(8) DEFAULT NULL COMMENT '币种',
  `reason` varchar(300) DEFAULT NULL COMMENT '申请原因',
  `status` varchar(24) NOT NULL COMMENT '状态：WAIT_APPROVAL 待审批/APPROVED 已通过/REJECTED 已驳回/CANCELED 已撤回',
  `approve_perm` varchar(64) DEFAULT NULL COMMENT '审批所需权限码，由业务类型决定',
  `applicant` varchar(40) NOT NULL COMMENT '申请人',
  `approver` varchar(40) DEFAULT NULL COMMENT '审批人',
  `approve_remark` varchar(300) DEFAULT NULL COMMENT '审批意见',
  `approved_at` datetime(6) DEFAULT NULL COMMENT '审批时间',
  `created_at` datetime(6) NOT NULL COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_approval_ticket_no` (`ticket_no`),
  KEY `idx_approval_ticket_status` (`status`),
  KEY `idx_approval_ticket_biz` (`biz_type`,`biz_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='审批工单';
