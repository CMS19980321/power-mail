package com.hncu.feign;

/**
 * @Author caimeisahng
 * @Date 2026/11/21 20:34
 * @Version 1.0
 * 订单业务模块调用购物车业务模块feign接口
 */


import com.hncu.domain.Basket;
import com.hncu.feign.sentinel.OrderBasketSentinel;
import com.hncu.model.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(value = "cart-service",fallback = OrderBasketSentinel.class)
public interface OrderBasketFeign {

    @GetMapping("p/shopCart/getBasketListByIds")
    Result<List<Basket>> getBasketListByIds(@RequestParam List<Long> ids);
}
