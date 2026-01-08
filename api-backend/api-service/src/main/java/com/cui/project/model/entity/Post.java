package com.cui.project.model.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 帖子
 *
 * @TableName post
 */
@TableName(value = "post")
@Data
public class Post implements Serializable {
    /**
     * id
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 年龄
     */
    @TableField("age")
    private Integer age;

    /**
     * 性别（0-男, 1-女）
     */
    @TableField("gender")
    private Integer gender;

    /**
     * 学历
     */
    @TableField("education")
    private String education;

    /**
     * 地点
     */
    @TableField("place")
    private String place;

    /**
     * 职业
     */
    @TableField("job")
    private String job;

    /**
     * 联系方式
     */
    @TableField("contact")
    private String contact;

    /**
     * 感情经历
     */
    @TableField("love_exp")
    private String loveExp;

    /**
     * 内容（个人介绍）
     */
    @TableField("content")
    private String content;

    /**
     * 照片地址
     */
    @TableField("photo")
    private String photo;

    /**
     * 状态（0-待审核, 1-通过, 2-拒绝）
     */
    @TableField("review_status")
    private Integer reviewStatus;

    /**
     * 审核信息
     */
    @TableField("review_message")
    private String reviewMessage;

    /**
     * 浏览数
     */
    @TableField("view_num")
    private Integer viewNum;

    /**
     * 点赞数
     */
    @TableField("thumb_num")
    private Integer thumbNum;

    /**
     * 创建用户 id
     */
    @TableField("user_id")
    private Long userId;

    /**
     * 创建时间
     */
    @TableField("create_time")
    private Date createTime;

    /**
     * 更新时间
     */
    @TableField("update_time")
    private Date updateTime;

    /**
     * 是否删除
     */
    @TableLogic
    @TableField("is_delete")
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}