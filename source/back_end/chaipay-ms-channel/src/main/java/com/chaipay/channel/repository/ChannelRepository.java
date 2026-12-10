package com.chaipay.channel.repository;

import com.chaipay.channel.entity.Channel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 渠道配置仓储。
 */
public interface ChannelRepository extends JpaRepository<Channel, Long> {

    /** 按通道编码查询。 */
    Optional<Channel> findByCode(String code);

    /** 后台列表：按优先级从高到低。 */
    List<Channel> findAllByOrderByPriorityDesc();
}