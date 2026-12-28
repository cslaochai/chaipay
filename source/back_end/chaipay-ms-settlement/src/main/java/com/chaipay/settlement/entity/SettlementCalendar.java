package com.chaipay.settlement.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 结算日历：按国家标记工作日 / 节假日 / 周末，供 T+N 日切顺延使用。 */
@TableName("settlement_calendar")
@Getter
@Setter
@NoArgsConstructor
public class SettlementCalendar {

    public static final String WORKDAY = "WORKDAY";
    public static final String HOLIDAY = "HOLIDAY";
    public static final String WEEKEND = "WEEKEND";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 日历号。 */
    private String calendarNo;

    /** 国家代码。 */
    private String countryCode;

    /** 日期。 */
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate bizDate;

    /** 类型：WORKDAY / HOLIDAY / WEEKEND。 */
    private String dayType;

    /** 节日名称。 */
    private String name;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createdAt = LocalDateTime.now();
}
