package com.hncu.feign.sentinel;

import com.hncu.domain.Basket;
import com.hncu.feign.OrderBasketFeign;
import com.hncu.model.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * @Author caimeisahng
 * @Date 2026/11/21 20:39
 * @Version 1.0
 */

@Component
@Slf4j
public class OrderBasketSentinel implements OrderBasketFeign {

    @Override
    public Result<List<Basket>> getBasketListByIds(List<Long> ids) {
        log.error("远程接口调用:根据购物车id集合查询购物车对象集合");
        return null;
    }

    @Override
    public Result<Boolean> removeBasketByOpenIdAndSkuIds(Map<String, Object> param) {
        log.error("远程接口调用:根据会员openID和商品skuId集合删除购物车记录失败");
        return null;
    }
}
