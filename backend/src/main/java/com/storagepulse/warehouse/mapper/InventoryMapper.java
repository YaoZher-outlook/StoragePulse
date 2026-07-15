package com.storagepulse.warehouse.mapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.storagepulse.warehouse.domain.Inventory;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface InventoryMapper extends BaseMapper<Inventory> {
    @Update("""
            UPDATE inventory
            SET quantity = #{quantity}, updated_at = CURRENT_TIMESTAMP(3)
            WHERE id = #{id} AND #{quantity} >= reserved_quantity
            """)
    int updateQuantityAtLeastReserved(@Param("id") Long id, @Param("quantity") int quantity);

    @Update("""
            UPDATE inventory
            SET reserved_quantity = reserved_quantity + #{quantity}, updated_at = CURRENT_TIMESTAMP(3)
            WHERE shelf_id = #{shelfId} AND sku_id = #{skuId}
              AND quantity - reserved_quantity >= #{quantity}
            """)
    int reserveAvailable(@Param("shelfId") Long shelfId, @Param("skuId") Long skuId, @Param("quantity") int quantity);

    @Update("""
            UPDATE inventory
            SET quantity = quantity - #{quantity}, reserved_quantity = reserved_quantity - #{quantity},
                updated_at = CURRENT_TIMESTAMP(3)
            WHERE shelf_id = #{shelfId} AND sku_id = #{skuId}
              AND quantity >= #{quantity} AND reserved_quantity >= #{quantity}
            """)
    int consumeReserved(@Param("shelfId") Long shelfId, @Param("skuId") Long skuId, @Param("quantity") int quantity);

    @Update("""
            UPDATE inventory
            SET reserved_quantity = reserved_quantity - #{quantity}, updated_at = CURRENT_TIMESTAMP(3)
            WHERE shelf_id = #{shelfId} AND sku_id = #{skuId}
              AND reserved_quantity >= #{quantity}
            """)
    int releaseReserved(@Param("shelfId") Long shelfId, @Param("skuId") Long skuId, @Param("quantity") int quantity);
}
