package day17;

import org.apache.ibatis.annotations.Select;

public interface DeviceMapper {
    @Select("SELECT name FROM device WHERE id = #{id}")
    String findNameById(long id);
}
