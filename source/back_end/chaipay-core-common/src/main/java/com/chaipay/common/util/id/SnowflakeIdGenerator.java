package com.chaipay.common.util.id;

import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;

import java.util.EnumSet;

/**
 * Hibernate 侧的发号入口：{@link SnowflakeId} 标记的实体在 insert 之前取号。
 *
 * <p>用执行前生成器而不是数据库自增，Spring Data 的 isNew 判断也就能按「id 为空 = 新对象」走 persist，
 * save 返回的仍是同一个实例，不会退化成 merge 之后多一次查询。
 */
public class SnowflakeIdGenerator implements BeforeExecutionGenerator {

    @Override
    public Object generate(SharedSessionContractImplementor session, Object owner, Object currentValue, EventType eventType) {
        return Snowflake.next();
    }

    /** 只在 insert 前取号；update 不动主键。 */
    @Override
    public EnumSet<EventType> getEventTypes() {
        return EnumSet.of(EventType.INSERT);
    }
}
