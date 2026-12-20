package com.hncu.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hncu.constant.BusinessEnum;
import com.hncu.domain.*;
import com.hncu.ex.handler.BusinessException;
import com.hncu.feign.OrderBasketFeign;
import com.hncu.feign.OrderMemberFeign;
import com.hncu.feign.OrderProdFeign;
import com.hncu.mapper.OrderItemMapper;
import com.hncu.mapper.OrderMapper;
import com.hncu.model.*;
import com.hncu.service.OrderItemService;
import com.hncu.service.OrderService;
import com.hncu.util.AuthUtils;
import com.hncu.vo.OrderStatusCount;
import com.hncu.vo.OrderVo;
import io.swagger.annotations.ApiOperation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.Mapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private OrderItemMapper orderItemMapper;

    @Autowired
    private OrderMemberFeign orderMemberFeign;

    @Autowired
    private OrderProdFeign orderProdFeign;

    @Autowired
    private OrderBasketFeign orderBasketFeign;


    @Autowired
    private OrderItemService orderItemService;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Override
    public Page<Order> queryOrderPage(Page<Order> page, String orderNumber, Integer status, Date startTime, Date endTime) {
        //多条件分页查询订单
        page = orderMapper.selectPage(page,new LambdaQueryWrapper<Order>()
                .eq(ObjectUtil.isNotNull(status),Order::getStatus,status)
                .between(ObjectUtil.isAllNotEmpty(startTime,endTime),Order::getCreateTime,startTime,endTime)
                .eq(StringUtils.hasText(orderNumber),Order::getOrderNumber,orderNumber)
                .orderByDesc(Order::getCreateTime)
        );
        //从订单分页对象中获取订单分页记录
        List<Order> orderList = page.getRecords();
        //判断是否有值
        if (CollectionUtils.isEmpty(orderList)) {
            return page;
        }
        //从订单记录中获取获取订单编号集合
        List<String> orderNumberList = orderList.stream().map(Order::getOrderNumber).collect(Collectors.toList());
        //根据订单编号查询所有订单商品条目对象集合
        List<OrderItem> orderItemList = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderNumber, orderNumberList));


        //循环遍历订单记录集合
        orderList.forEach(order -> {
            //从订单商品条目对象集合中过滤出与当前订单记录编号一致的商品条目对象集合
            //orderItemList 是一个 List<OrderItem> 类型的集合，存储了订单明细对象。
            //.stream() 将列表转换为一个流，以便进行函数式操作（如过滤、映射等）。
            //.filter(...) 是流的中间操作，用于筛选符合条件的元素。
            //orderItem -> ... 是 Lambda 表达式，参数 orderItem 代表流中的每一个 OrderItem 对象。
            List<OrderItem> itemList = orderItemList.stream()
                    .filter(orderItem -> orderItem.getOrderNumber().equals(order.getOrderNumber()))
                    .collect(Collectors.toList());

            order.setOrderItems(itemList);
        });


        return page;
    }

    @Override
    public Order queryOrderDetailByOrderNumber(Long orderNumber) {
        //根据订单编号查询订单信息
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNumber, orderNumber));
        //根据订单编号查询订单商品条目对象集合
        List<OrderItem> orderItemList = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderNumber, orderNumber));
        order.setOrderItems(orderItemList);
        //从订单记录中获取订单收货标识
        Long addrOrderId = order.getAddrOrderId();
        //远程调用，根据守护地址标识查询地址详情
        Result<MemberAddr> result = orderMemberFeign.getMemberAddrById(addrOrderId);
        //判断结果
        if (result.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new BusinessException("远程接口调用失败，根据收货地址标识查询收货地址信息");
        }

        //获取数据
        MemberAddr memberAddr = result.getData();
        order.setUserAddrOrder(memberAddr);

        //远程接口调用，根据openId查询会员昵称
        Result<String> result12 = orderMemberFeign.getNickNameByOpenId(order.getOpenId());
        if (result12.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new BusinessException("远程接口调用失败，根据会员openId查询会员昵称");
        }
        //获取数据
        String nickName = result12.getData();
        order.setNickName(nickName);


        return order;
    }


    @Override
    public Page<Order> queryMemberOrderPage(Long current, Long size, Long status) {
        //获取会员openId
        String openId = AuthUtils.getMemberOpenId();
        //创建订单分页对象
        Page<Order> page = new Page<>(current, size);
        //分页查询订单会员列表
        page = orderMapper.selectPage(page, new LambdaQueryWrapper<Order>()
                .eq(Order::getOpenId,openId)
                .eq(0 != status,Order::getStatus,status)
                .eq(Order::getDeleteStatus,0)//查询未删除状态的订单
                .orderByDesc(Order::getCreateTime)
        );

        //从订单分页对象中获取订单记录集合
        List<Order> orderList = page.getRecords();
        //判断是否有值
        if (CollectionUtils.isEmpty(orderList)) {
            return page;
        }
        //从订单集合中获取订单编号的集合
        List<String> orderNumberList = orderList.stream().map(Order::getOrderNumber).collect(Collectors.toList());
        //根据订单编号集合查询订单商品条目集合
        List<OrderItem> orderItemList = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderNumber,orderNumberList)
        );
        //循环遍历订单集合
        orderList.forEach(order -> {
            //从所有商品条目对象集合中过滤出与当前订单订单编号一直的商品条目对象集合
            List<OrderItem> itemList = orderItemList.stream().filter(orderItem -> orderItem.getOrderNumber().equals(order.getOrderNumber()))
                    .collect(Collectors.toList());
            order.setOrderItemDtos(itemList);
        });
        return page;
    }

    @Override
    public Order queryMemberOrderDetailByOrderNumber(String orderNumber) {
        //根据订单编号查询订单信息
        Order order = orderMapper.selectOne(new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNumber,orderNumber)
        );
        //判断订单是否存在
        if (ObjectUtil.isNull(order)) {
            throw new BusinessException("订单编号不存在");
        }
        //远程调用，查询订单收货地址对象
        Result<MemberAddr> result = orderMemberFeign.getMemberAddrById(order.getAddrOrderId());
        if (BusinessEnum.OPERATION_FAIL.getCode().equals(result.getCode())) {
            throw new BusinessException("查询订单收货地址失败");
        }
        //获取订单收货地址对象
        MemberAddr memberAddr = result.getData();
        order.setUserAddrDto(memberAddr);
        //根据订单编号查询订单条目对象集合
        List<OrderItem> orderItemList = orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .eq(OrderItem::getOrderNumber,orderNumber)
        );

        order.setOrderItemDtos(orderItemList);
        return order;
    }

    @Override
    public Boolean receiptMemberOrder(String orderNumber) {
        //创建订单对象
        Order order = new Order();
        order.setUpdateTime(new Date());
        order.setFinallyTime(new Date());
        order.setStatus(5);//无待评价涉及，直接到已完成
        return orderMapper.update(order,new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNumber,orderNumber)
        ) > 0;
    }

    @Override
    public Boolean removeMemberOrderByOrderNumber(String orderNumber) {
        Order order = new Order();
        order.setDeleteStatus(1);
        order.setUpdateTime(new Date());
        return orderMapper.update(order,new LambdaQueryWrapper<Order>()
                .eq(Order::getOrderNumber,orderNumber)
        )>0;
    }

    @Override
    public OrderStatusCount queryMemberOrderStatusCount() {
        //获取会员openid
        String memberOpenId = AuthUtils.getMemberOpenId();
        //根据会员openid查询待支付订单数量
        Long unPay = orderMapper.selectCount(new LambdaQueryWrapper<Order>()
                .eq(Order::getOpenId, memberOpenId)
                .eq(Order::getStatus, 1)
        );

        //根据会员openid查询待待发货订单数量
        Long payed = orderMapper.selectCount(new LambdaQueryWrapper<Order>()
                .eq(Order::getOpenId, memberOpenId)
                .eq(Order::getStatus, 2)
        );

        //根据会员openid查询待收货订单数量
        Long consignment = orderMapper.selectCount(new LambdaQueryWrapper<Order>()
                .eq(Order::getOpenId, memberOpenId)
                .eq(Order::getStatus, 3)
        );
        return OrderStatusCount
                .builder()
                .unPay(unPay)
                .payed(payed)
                .consignment(consignment)
                .build();
    }

    @Override
    public OrderVo queryMemberOrderConformVo(OrderConfirmParam orderConfirmParam) {
        //创建订单确认页面对象
        OrderVo orderVo = new OrderVo();
        //获取会员OpenId
        String openId = AuthUtils.getMemberOpenId();
        //远程调用:根据会员OpenId查询会员收货地址
        Result<MemberAddr> result = orderMemberFeign.getMemberDefaultAddrByOpenId(openId);
        //判断查询结构
        if (result.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new BusinessException("远程调用:根据会员openID查询会员默认收货地址");
        }
        //获取数据
        MemberAddr memberAddr = result.getData();
        orderVo.setMemberAddr(memberAddr);
        //从 订单确认页面参数对象 获取购物车id集合
        List<Long> basketIds = orderConfirmParam.getBasketIds();
        //判断订单确认页面参数来自哪里
        if (CollectionUtils.isEmpty(basketIds)) {
            //购物车id集合为空 -> 说明:请求来自于商品详情页
            productToOrderConfirm(orderConfirmParam.getOrderItem(),orderVo);
        }else {
            //购物车id集合不为空  -> 说明:请求来自于购物车页面
            orderVo.setSource(1);
            cartToOrderConfirm(basketIds,orderVo);
            
        }

        return orderVo;
    }

    /**
     * 会员提交订单:
     * 1.判断订单来源。如果请求是来自于购物车页面，那么我们需要将购买的商品在购物车中的记录删除掉
     * 2.修改商品prod和sku库存数量 -> 返回:修改商品prod和sku的库存数量
     * 3.写订单(1.写订单表order 2.写订单条目表order_item)
     * 4.解决超时未支付的问题(通过延时队列和死信队列处理消息未支付的问题)
     * @param orderVo
     * @return
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String submitOrder(OrderVo orderVo) {
        //获取会员openId
        String openId = AuthUtils.getMemberOpenId();
        //获取订单请求来源标识
        Integer source = orderVo.getSource();
        //判断请求来源
        if (source == 1) {
            //提交订单的请求来自于购物车页面 -> 删除会员购买商品在购物车中的记录
            clearMemberCheckedBasket(openId,orderVo);
        }
        //修改商品sku和prod的库存数量
        ChangeStock changeStock = changeProdAndSkuStock(orderVo);

        return null;
    }


    private ChangeStock changeProdAndSkuStock(OrderVo orderVo) {
        //创建商品prod购买数量对象List集合
        List<ProdChange> prodChangeList = new ArrayList<>();
        //创建商品sku购买梳理对象List集合
        List<SkuChange> skuChangeList = new ArrayList<>();

        //获取订单店铺对象List集合
        List<ShopOrder> shopOrderList = orderVo.getShopCartOrders();
        //循环遍历单店铺对象List集合
        shopOrderList.forEach(shopOrder -> {
            //获取店铺的订单商品条目对象List集合
            List<OrderItem> orderItemList = shopOrder.getShopOrderItems();
            //循环遍历订单商品条目对象List集合
            orderItemList.forEach(orderItem -> {
                //获取商品prodId
                Long prodId = orderItem.getProdId();
                //获取商品skuId
                Long skuId = orderItem.getSkuId();
                //获取商品购买数量
                //注意:这里添加-1是为了后续恢复库存时不重复写同一个sql
                Integer prodCount = orderItem.getProdCount()*-1;

                //判断当前商品prodId是否在prodChangeList集合中出现过
                List<ProdChange> oneProdChange = prodChangeList.stream()
                        .filter(prodChange -> prodChange.getProdId().equals(prodId))
                        .collect(Collectors.toList());
                if (CollectionUtils.isEmpty(oneProdChange)) {
                    //当前订单条目对象的商品prodId没有出现过
                    //创建商品prod购买数量对象
                    ProdChange prodChange = new ProdChange(prodId,prodCount);
                    //场景上坡sku购买数量对象
                    SkuChange skuChange = new SkuChange(skuId,prodCount);

                    prodChangeList.add(prodChange);
                    skuChangeList.add(skuChange);
                } else {
                    //当前订单条目对象的商品prodId出现过
                    //获取之前商品的prodChange
                    ProdChange beforeProdChange = oneProdChange.get(0);
                    //计算prod一共购买的数量
                    int finalCount = beforeProdChange.getCount() + prodCount;
                    beforeProdChange.setCount(finalCount);
                    //创建商品sku购买数量对象(商品prod和sku表为一对多的关系，这里prod重复的情况下要额外新增一组skuChange)
                    SkuChange skuChange = new SkuChange(skuId, prodCount);
                    skuChangeList.add(skuChange);
                }


            });


        });


        ChangeStock changeStock = new ChangeStock(prodChangeList,skuChangeList);
        //远程调用:修改prod和sku库存的数量
        Result<Boolean> result = orderProdFeign.changeProdAndSkuStock(changeStock);
        //判断操作结果
        if (result.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new RuntimeException("远程调用:修改prod和sku库存的数量失败");
        }
        Boolean resultData = result.getData();
        if (!resultData) {
            throw new RuntimeException("远程调用:修改prod和sku库存的数量失败");
        }
        return changeStock;
    }


    /**
     * 处理请求来自购物车页面
     * @param basketIds
     * @param orderVo
     *
     * 对应思路:
     * 购物车id -> 购物车记录 -> 购物车商品数量
     *                     -> 商品skuId ->商品sku对象 ->商品单价
     *
     * 购物车商品数量与单价 ->单个商品总金额->计算所有单个总商品总金额的和
     */
    private void cartToOrderConfirm(List<Long> basketIds, OrderVo orderVo) {
        //判断购物车id是否有值
        if (CollectionUtils.isEmpty(basketIds)) {
            return;
        }
        //远程调用，根据购物车id集合查询购物车对象集合
        Result<List<Basket>> result = orderBasketFeign.getBasketListByIds(basketIds);
        //判断操作结果
        if (result.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw  new BusinessException("远程调用:根据购物车id查询购物车对象集合失败");
        }
        //获取数据
        List<Basket> basketList = result.getData();
        //从购物车对象集合中获取skuId集合
        List<Long> skuIdList = basketList.stream().map(Basket::getSkuId).collect(Collectors.toList());
        //远程调用:根据商品skuId集合查询sku对象集合
        Result<List<Sku>> skuResult = orderProdFeign.getSKuListBySkuIds(skuIdList);
        //判断操作结果
        if (skuResult.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new BusinessException("根据商品skuId集合查询sku对象集合失败");
        }
        //获取数据
        List<Sku> skuList = skuResult.getData();

        List<ShopOrder> shopOrderList = new ArrayList<>();

        //将购物车记录按照按照店铺标识进行分组
        Map<Long, List<Basket>> allShopOrderMap = basketList.stream().collect(Collectors.groupingBy(Basket::getShopId));
        //创建所有单个商品金额总额集合
        List<BigDecimal> oneSkuTotalAmounts = new ArrayList<>();
        //创建所有单个商品购买数量的集合
        List<Integer> oneSkuAmounts = new ArrayList<>();

        //循环遍历所有订单店铺Map集合
        allShopOrderMap.forEach((shopId,baskets) ->{
            //创建订单店铺对象
            ShopOrder shopOrder = new ShopOrder();
            //创建订单商品条目对象结合
            ArrayList<OrderItem> orderItemList = new ArrayList<>();
            //循环百年来 当前订单店铺对象中 的 购物车记录集合
            baskets.forEach(basket -> {
                //商品购买数量
                Integer prodCount = basket.getProdCount();
                oneSkuAmounts.add(prodCount);
                //商品id
                Long prodId = basket.getProdId();
                //获取商品skuId
                Long skuId = basket.getSkuId();

                //创建商品条目对象
                OrderItem orderItem = new OrderItem();

                orderItem.setProdCount(prodCount);
                orderItem.setShopId(shopId);
                orderItem.setCommSts(0);
                orderItem.setProdId(prodId);
                orderItem.setSkuId(skuId);
                orderItem.setCreateTime(new Date());

                //从 商品sku对象集合 中过滤出 与当前购物车记录 中skuId一致的sku对象
                Sku sku1 = skuList.stream()
                        .filter(sku -> sku.getSkuId().equals(skuId))
                        .collect(Collectors.toList())
                        .get(0);
                //将商品sku对象中的值赋值到商品条目对象中去
                BeanUtils.copyProperties(sku1,orderItem);
                //计算单个商品的总金额
                BigDecimal oneSkuTotalAmount = sku1.getPrice().multiply(new BigDecimal(prodCount));
                oneSkuTotalAmounts.add(oneSkuTotalAmount);
                orderItemList.add(orderItem);


            });

            shopOrder.setShopId(shopId);
            shopOrder.setShopOrderItems(orderItemList);
            shopOrderList.add(shopOrder);
        });

        //计算所有商品数量的总和
        Integer allSkuAmount = oneSkuAmounts.stream().reduce(Integer::sum).get();
        orderVo.setTotalCount(allSkuAmount);
        //计算所有商品总金额
        BigDecimal allSkuTotalAmount = oneSkuTotalAmounts.stream().reduce(BigDecimal::add).get();
        orderVo.setTotal(allSkuTotalAmount);
        orderVo.setActualTotal(allSkuTotalAmount);
        if (allSkuTotalAmount.compareTo(new BigDecimal(99)) == -1) {
            orderVo.setTransfee(new BigDecimal(6));
            orderVo.setActualTotal(allSkuTotalAmount.add(new BigDecimal(6)));
        }

        orderVo.setShopCartOrders(shopOrderList);


    }


    /**
     * 处理请求来自于商品详情页面
     * @param orderItem
     * @param orderVo
     */
    private void productToOrderConfirm(OrderItem orderItem, OrderVo orderVo) {
        Long shopId = orderItem.getShopId();
        //创建订单店铺对象集合
        List<ShopOrder> shopOrderList = new ArrayList<>();
        //创建订单店铺对象
        ShopOrder shopOrder = new ShopOrder();
        //创建订单条目对象集合
        List<OrderItem> orderItemList = new ArrayList<>();

        //获取商品skuId
        Long skuId = orderItem.getSkuId();
        //远程调用:根据商品skuId获取商品sku对象
        Result<List<Sku>> result = orderProdFeign.getSKuListBySkuIds(Arrays.asList(skuId));
        //判断操作结果
        if (result.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new BusinessException("远程调用:根据商品skuId查询商品sku对象 失败");

        }
        //获取数据
        List<Sku> skuList = result.getData();
        //获取商品sku对象
        Sku sku = skuList.get(0);
        //获取商品购买数量
        Integer prodCount = orderItem.getProdCount();
        //计算单个商品总金额
        BigDecimal oneSkuTotalAmount = sku.getPrice().multiply(new BigDecimal(prodCount));

        //给订单条目对象属性赋值
        orderItem.setShopId(shopId);
        orderItem.setCreateTime(new Date());
        orderItem.setCommSts(0);
        orderItem.setProductTotalAmount(oneSkuTotalAmount);
        //将商品sku对象中的属性赋copy到订单商品条目对象中去
        BeanUtils.copyProperties(sku,orderItem);

        orderItemList.add(orderItem);
        shopOrder.setShopId(shopId);
        shopOrder.setShopOrderItems(orderItemList);

        shopOrderList.add(shopOrder);



        //补充订单确认页面对象数据
        orderVo.setShopCartOrders(shopOrderList);
        orderVo.setTotal(oneSkuTotalAmount);
        orderVo.setTotalCount(prodCount);
        orderVo.setActualTotal(oneSkuTotalAmount);
        //运费:购物测商品总金额超99元，免运费，如果小于99元，运费6元
        //默认实现的compareTo函数
        // -1是 oneSkuTotalAmount <  99 的情况
        if (oneSkuTotalAmount.compareTo(new BigDecimal(99)) == -1) {
            orderVo.setTransfee(new BigDecimal(6));
            orderVo.setActualTotal(oneSkuTotalAmount.add(new BigDecimal(6)));
        }



    }

    /**
     * 会员提交订单:删除会员购买商品在购物车中的记录
     * @param openId
     * @param orderVo
     */
    private void clearMemberCheckedBasket(String openId, OrderVo orderVo) {
        //创建所有商品skuId的List集合
        List<Long> allSkuIds = new ArrayList<>();
        //获取订单店铺对象的集合
        List<ShopOrder> shopCartOrders = orderVo.getShopCartOrders();
        //循环遍历订单店铺对象集合
        shopCartOrders.forEach(shopOrder -> {
            //获取店铺对象的订单商品条目对象LIst集合
            List<OrderItem> orderItemList = shopOrder.getShopOrderItems();
            //从订单商品条目对象List集合中获取商品skuId的List集合
            List<Long> skuIdList = orderItemList.stream()
                    .map(OrderItem::getSkuId)
                    .collect(Collectors.toList());
            allSkuIds.addAll(skuIdList);

        });
        //准备参数
        Map<String, Object> param = new HashMap<>();
        param.put("openId",openId);
        param.put("skuIdList",allSkuIds);
        //远程调用:根据会员openID和商品skuId集合删除购物车记录
        Result<Boolean> result = orderBasketFeign.removeBasketByOpenIdAndSkuIds(param);
        if (result.getCode().equals(BusinessEnum.OPERATION_FAIL.getCode())) {
            throw new BusinessException("远程调用:根据会员openID和商品skuId集合删除购物车记录失败");
        }


    }


}


















