package com.hncu.model;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @Author caimeisahng
 * @Date 2026/12/13 4:54
 * @Version 1.0
 * 商品Sku购买数量对象
 */

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@ApiModel("商品Prod购买数量对象")
public class SkuChange {
    @ApiModelProperty("商品skuId")
    private Long prodId;

    @ApiModelProperty("商品购买梳理")
    private Integer count;
}
