package com.storagepulse.warehouse;

import com.storagepulse.warehouse.mapper.InventoryMapper;
import org.apache.ibatis.annotations.Update;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class InventoryMapperContractTest {
    @Test
    void reserveConsumeAndReleaseAreConditionalAtomicUpdates() throws Exception {
        assertSql("updateQuantityAtLeastReserved", "SET quantity = #{quantity}");
        assertSql("updateQuantityAtLeastReserved", "#{quantity} >= reserved_quantity");
        assertSql("reserveAvailable", "quantity - reserved_quantity >= #{quantity}");
        assertSql("consumeReserved", "reserved_quantity >= #{quantity}");
        assertSql("releaseReserved", "reserved_quantity = reserved_quantity - #{quantity}");
    }

    private void assertSql(String methodName, String expected) throws Exception {
        Method method = "updateQuantityAtLeastReserved".equals(methodName)
                ? InventoryMapper.class.getMethod(methodName, Long.class, int.class)
                : InventoryMapper.class.getMethod(methodName, Long.class, Long.class, int.class);
        String sql = String.join(" ", method.getAnnotation(Update.class).value()).replaceAll("\\s+", " ");
        assertThat(sql).contains(expected);
    }
}
