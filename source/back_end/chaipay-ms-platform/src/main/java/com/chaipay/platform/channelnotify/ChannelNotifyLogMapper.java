package com.chaipay.platform.channelnotify;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.chaipay.common.mybatis.BaseRepository;
import org.apache.ibatis.annotations.Mapper;

import java.util.Optional;

/**
 * 入站回调流水仓储。
 */
@Mapper
public interface ChannelNotifyLogMapper extends BaseRepository<ChannelNotifyLog> {

    /**
     * 按事件号查：重复推送靠它拦。
     *
     * @param eventId 事件号
     * @return 流水
     */
    default Optional<ChannelNotifyLog> findByEventId(String eventId) {
        return Optional.ofNullable(selectOne(Wrappers.<ChannelNotifyLog>lambdaQuery()
                .eq(ChannelNotifyLog::getEventId, eventId)));
    }
}
