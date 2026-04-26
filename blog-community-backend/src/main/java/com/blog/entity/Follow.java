package com.blog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("tb_follow")
public class Follow {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private Long followUserId;
    private LocalDateTime createTime;
    @TableLogic
    private Integer isDeleted;
}
