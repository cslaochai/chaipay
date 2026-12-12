package com.chaipay.channel.repository;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.channel.entity.Channel;
import com.chaipay.common.mybatis.BaseRepository;

import java.util.List;
import java.util.Optional;

/**
 * 渠道配置仓储。
 */
public interface ChannelRepository extends BaseRepository<Channel> {

    /** 按通道编码查询。 */
    default Optional<Channel> findByCode(String code) {
        return Optional.ofNullable(selectOne(Wrappers.<Channel>lambdaQuery()
                .eq(Channel::getCode, code)));
    }

    /** 后台列表：按优先级从高到低。 */
    default List<Channel> findAllByOrderByPriorityDesc() {
        return selectList(Wrappers.<Channel>lambdaQuery().orderByDesc(Channel::getPriority));
    }
}
