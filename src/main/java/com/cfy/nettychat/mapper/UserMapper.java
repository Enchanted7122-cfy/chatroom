package com.cfy.nettychat.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cfy.nettychat.entity.UserEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {
}
