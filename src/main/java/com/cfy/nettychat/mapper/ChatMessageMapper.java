package com.cfy.nettychat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cfy.nettychat.entity.ChatMessageEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessageEntity> {
}
