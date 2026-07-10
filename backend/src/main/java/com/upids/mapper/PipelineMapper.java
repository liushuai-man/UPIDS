package com.upids.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.upids.entity.Pipeline;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 管线 Mapper
 */
@Mapper
public interface PipelineMapper extends BaseMapper<Pipeline> {

    /**
     * 使用 PostGIS 函数直接获取管线 GeoJSON，绕过类型处理器
     */
    @Select("SELECT p.pipeline_id as \"pipelineId\", p.pipeline_name as \"pipelineName\", " +
            "p.material_type as \"materialType\", p.diameter, p.status, " +
            "ST_AsGeoJSON(p.geo_coordinates)::json as geometry, " +
            "COALESCE(dc.defect_count, 0) as \"defectCount\" " +
            "FROM pipeline p LEFT JOIN " +
            "(SELECT pipeline_id, COUNT(*) as defect_count FROM defect WHERE resolved = false GROUP BY pipeline_id) dc " +
            "ON p.pipeline_id = dc.pipeline_id " +
            "WHERE p.geo_coordinates IS NOT NULL")
    List<Map<String, Object>> selectPipelinesWithGeoJSON();

    /**
     * 直接插入带PostGIS几何数据的管线
     */
    /**
     * 获取管线起点坐标（WKT格式），用于给缺陷设置位置
     */
    @Select("SELECT ST_AsText(ST_StartPoint(geo_coordinates)) FROM pipeline WHERE pipeline_id = #{pipelineId}")
    String getPipelineStartPointWKT(@Param("pipelineId") String pipelineId);

    @Insert("INSERT INTO pipeline (pipeline_id, pipeline_name, geo_coordinates, material_type, diameter, install_time, region_code, status, created_at, updated_at) " +
            "VALUES (#{pipelineId}, #{pipelineName}, ST_GeomFromText(#{wkt}, 4326), #{materialType}, #{diameter}, #{installTime}, #{regionCode}, #{status}, #{createdAt}, #{updatedAt})")
    int insertWithGeo(@Param("pipelineId") String pipelineId,
                      @Param("pipelineName") String pipelineName,
                      @Param("wkt") String wkt,
                      @Param("materialType") String materialType,
                      @Param("diameter") BigDecimal diameter,
                      @Param("installTime") LocalDate installTime,
                      @Param("regionCode") String regionCode,
                      @Param("status") Integer status,
                      @Param("createdAt") LocalDateTime createdAt,
                      @Param("updatedAt") LocalDateTime updatedAt);
}
