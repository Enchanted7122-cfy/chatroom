package com.cfy.nettychat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cfy.nettychat.entity.GroupMemberEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface GroupMemberMapper extends BaseMapper<GroupMemberEntity> {
}

