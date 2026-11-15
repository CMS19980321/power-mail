package com.hncu.feign;

import com.hncu.domain.Sku;
import com.hncu.feign.sentinel.OrderProdSentinel;
import com.hncu.model.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

/**
 * @Author caimeisahng
 * @Date 2026/11/8 20:56
 * @Version 1.0
 * 订单业务模块调用商品业务模块:feign接口
 */

@FeignClient(value = "product-service",fallback = OrderProdSentinel.class)
@Component
public interface OrderProdFeign {
    @GetMapping("prod/prod/getSkuListBySkuIDs")
    Result<List<Sku>> getSKuListBySkuIds(@RequestParam List<Long> skuIds);
}
