package com.hncu.model;

import io.swagger.annotations.Api;
import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * @Author caimeisahng
 * @Date 2026/12/13 5:01
 * @Version 1.0
 * 商品prod和sku购买数量对象
 */

@ApiModel("商品prod和sku购买数量对象")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Data
public class ChangeStock {
    @ApiModelProperty("商品prod购买数量对象List集合")
    private List<ProdChange> prodChangeList;
    @ApiModelProperty("商品sku购买数量对象List集合")
    private List<SkuChange> skuChangeList;



}
