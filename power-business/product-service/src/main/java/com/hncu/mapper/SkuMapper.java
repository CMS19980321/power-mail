package com.hncu.mapper;


import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hncu.domain.Sku;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface SkuMapper extends BaseMapper<Sku> {

    @Update("")
    Integer updateSkuStock(@Param("skuId") Long skuId, Integer count, Integer version);
}