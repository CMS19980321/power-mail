package com.hncu.feign.sentinel;

import com.hncu.domain.Sku;
import com.hncu.feign.OrderProdFeign;
import com.hncu.model.ChangeStock;
import com.hncu.model.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * @Author caimeisahng
 * @Date 2026/11/8 21:02
 * @Version 1.0
 */

@Component
@Slf4j
public class OrderProdSentinel implements OrderProdFeign {
    @Override
    public Result<List<Sku>> getSKuListBySkuIds(List<Long> skuIds) {
        log.error("远程调用:根据skuId集合查询上面sku对象集合失败");
        return null;
    }

    @Override
    public Result<Boolean> changeProdAndSkuStock(ChangeStock changeStock) {
        log.error("远程调用:修改prod和sku库存的数量失败");
        return null;
    }
}
