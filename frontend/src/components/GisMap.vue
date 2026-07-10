<template>
  <div class="gis-map-container">
    <div ref="mapContainer" class="map"></div>
    <div v-if="!mapLoaded && !mapError" class="map-loading">
      <div class="loading-spinner"></div>
      <span>地图加载中...</span>
    </div>
    <div v-if="mapError" class="map-error">
      <span>地图加载失败，请检查网络连接</span>
      <el-button type="primary" size="small" @click="reloadMap"
        >重新加载</el-button
      >
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch, nextTick } from 'vue';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import type { GeoJSONFeatureCollection, GeoJSONFeature } from '@/types/api';

interface Props {
  center?: [number, number];
  zoom?: number;
  pipelines?: GeoJSONFeatureCollection | null;
  defects?: GeoJSONFeatureCollection | null;
  pipelineOpacity?: number;
  defectOpacity?: number;
}

const props = withDefaults(defineProps<Props>(), {
  center: () => [39.9, 116.4],
  zoom: 12,
  pipelines: null,
  defects: null,
  pipelineOpacity: 0.8,
  defectOpacity: 0.9,
});

const emit = defineEmits<{
  'click-pipeline': [feature: GeoJSONFeature];
  'click-defect': [feature: GeoJSONFeature];
  'map-ready': [];
}>();

const mapContainer = ref<HTMLElement>();
const mapLoaded = ref(false);
const mapError = ref(false);
let map: L.Map | null = null;
let pipelineLayer: L.GeoJSON | null = null;
let defectLayer: L.GeoJSON | null = null;
let pipelineLayerGroup: L.LayerGroup | null = null;
let defectLayerGroup: L.LayerGroup | null = null;

// 底图服务列表（中文地图）
const tileLayers = [
  {
    url: 'https://webrd0{s}.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8&x={x}&y={y}&z={z}',
    options: {
      attribution: '&copy; 高德地图',
      minZoom: 3,
      maxZoom: 18,
      subdomains: ['1', '2', '3', '4'],
    },
  },
  {
    url: 'https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png',
    options: {
      attribution: '&copy; OpenStreetMap contributors &copy; CARTO',
      minZoom: 3,
      maxZoom: 18,
      subdomains: 'abcd',
    },
  },
  {
    url: 'https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png',
    options: {
      attribution: '&copy; OpenStreetMap contributors',
      minZoom: 3,
      maxZoom: 19,
    },
  },
];

// 缺陷等级对应颜色
const severityColor = (level: number): string => {
  if (level >= 4) return '#f56c6c';
  if (level >= 2) return '#e6a23c';
  return '#f9e56b';
};

// 缺陷类型中文
const defectTypeLabel = (type: string): string => {
  const map: Record<string, string> = {
    crack: '裂缝',
    corrosion: '腐蚀',
    fracture: '断裂',
    none: '无缺陷',
  };
  return map[type] || type;
};

// 尝试加载底图，失败则切换到下一个
const loadTileLayer = (index: number = 0): void => {
  if (!map || index >= tileLayers.length) {
    mapError.value = true;
    return;
  }

  const layerConfig = tileLayers[index];
  const layer = L.tileLayer(layerConfig.url, {
    ...layerConfig.options,
    crossOrigin: true,
    keepBuffer: 2,
  });

  let errorCount = 0;
  const maxErrors = 3;

  layer.on('tileerror', () => {
    errorCount++;
    if (errorCount >= maxErrors) {
      layer.remove();
      loadTileLayer(index + 1);
    }
  });

  layer.on('load', () => {
    mapLoaded.value = true;
  });

  layer.addTo(map);
};

// 初始化地图
const initMap = async () => {
  if (!mapContainer.value) return;

  await nextTick();

  map = L.map(mapContainer.value, {
    center: props.center,
    zoom: props.zoom,
    zoomControl: false,
    minZoom: 3,
    maxZoom: 18,
    worldCopyJump: true,
    preferCanvas: true,
    renderer: L.canvas({ padding: 0.5 }),
  });

  L.control.zoom({ position: 'topright' }).addTo(map);

  pipelineLayerGroup = L.layerGroup().addTo(map);
  defectLayerGroup = L.layerGroup().addTo(map);

  loadTileLayer(0);

  setTimeout(() => {
    if (!mapLoaded.value && !mapError.value) {
      mapLoaded.value = true;
    }
  }, 3000);

  emit('map-ready');
};

// 渲染管线图层
const renderPipelines = () => {
  if (!map || !pipelineLayerGroup) return;
  pipelineLayerGroup.clearLayers();

  if (!props.pipelines || !props.pipelines.features?.length) return;

  const currentZoom = map.getZoom();
  const weight = currentZoom >= 15 ? 6 : currentZoom >= 12 ? 5 : 4;

  // 先渲染阴影层（增加视觉效果）
  const shadowLayer = L.geoJSON(props.pipelines as any, {
    style: () => ({
      color: '#000000',
      weight: weight + 4,
      opacity: 0.2,
      lineCap: 'round',
      lineJoin: 'round',
    }),
  });
  pipelineLayerGroup.addLayer(shadowLayer);

  // 主管线层
  pipelineLayer = L.geoJSON(props.pipelines as any, {
    style: (feature) => {
      const defectCount = feature?.properties?.defectCount || 0;
      let color = '#409eff'; // 默认蓝色
      if (defectCount > 3)
        color = '#f56c6c'; // 红色-高风险
      else if (defectCount > 0) color = '#e6a23c'; // 橙色-有缺陷

      return {
        color,
        weight,
        opacity: props.pipelineOpacity,
        lineCap: 'round',
        lineJoin: 'round',
      };
    },
    onEachFeature: (feature, layer) => {
      const p = feature.properties;
      const defectCount = p.defectCount || 0;
      const statusText =
        defectCount > 3 ? '高风险' : defectCount > 0 ? '有缺陷' : '正常';
      const statusColor =
        defectCount > 3 ? '#f56c6c' : defectCount > 0 ? '#e6a23c' : '#67c23a';

      const popupContent = `
        <div style="min-width:200px">
          <h4 style="margin:0 0 8px;font-size:14px;color:#303133">${p.pipelineName || p.pipelineId}</h4>
          <p style="margin:4px 0;font-size:12px"><b>编号：</b>${p.pipelineId}</p>
          <p style="margin:4px 0;font-size:12px"><b>材质：</b>${p.materialType || '-'}</p>
          <p style="margin:4px 0;font-size:12px"><b>管径：</b>${p.diameter ? p.diameter + 'mm' : '-'}</p>
          <p style="margin:4px 0;font-size:12px"><b>缺陷数：</b><span style="color:${statusColor};font-weight:bold">${defectCount}</span></p>
          <p style="margin:4px 0;font-size:12px"><b>状态：</b><span style="color:${statusColor}">${statusText}</span></p>
        </div>
      `;
      layer.bindPopup(popupContent, { maxWidth: 260 });
      layer.on('click', () => {
        emit('click-pipeline', feature as unknown as GeoJSONFeature);
      });
    },
  });
  pipelineLayerGroup.addLayer(pipelineLayer);
};

// 渲染缺陷图层
const renderDefects = () => {
  if (!map || !defectLayerGroup) return;
  defectLayerGroup.clearLayers();

  if (!props.defects || !props.defects.features?.length) return;

  const currentZoom = map.getZoom();
  const radius =
    currentZoom >= 15 ? 10 : currentZoom >= 12 ? 8 : currentZoom >= 10 ? 6 : 4;

  defectLayer = L.geoJSON(props.defects as any, {
    pointToLayer: (_feature, latlng) => {
      const level = _feature.properties?.severityLevel || 1;
      const isResolved =
        _feature.properties?.resolved === true ||
        _feature.properties?.resolved === 'true';
      const color = isResolved ? '#909399' : severityColor(level);
      return L.circleMarker(latlng, {
        radius: isResolved ? radius * 0.7 : radius,
        fillColor: color,
        color: isResolved ? '#c0c4cc' : '#fff',
        weight: currentZoom >= 12 ? 2 : 1,
        opacity: 1,
        fillOpacity: isResolved ? 0.4 : props.defectOpacity,
      });
    },
    onEachFeature: (feature, layer) => {
      const p = feature.properties;
      const isResolved = p.resolved === true || p.resolved === 'true';
      const statusBadge = isResolved
        ? '<span style="background:#67c23a;color:#fff;padding:1px 6px;border-radius:4px;font-size:11px;margin-left:6px">已修复</span>'
        : '';
      const popupContent = `
        <div style="min-width:180px">
          <h4 style="margin:0 0 8px;font-size:14px">${defectTypeLabel(p.defectType)} 缺陷${statusBadge}</h4>
          <p style="margin:4px 0;font-size:12px"><b>缺陷ID：</b>${p.defectId}</p>
          <p style="margin:4px 0;font-size:12px"><b>管线：</b>${p.pipelineId}</p>
          <p style="margin:4px 0;font-size:12px"><b>类型：</b>${defectTypeLabel(p.defectType)}</p>
          <p style="margin:4px 0;font-size:12px"><b>等级：</b>${p.severityLevel}/5</p>
        </div>
      `;
      layer.bindPopup(popupContent, { maxWidth: 240 });
      layer.on('click', () => {
        emit('click-defect', feature as unknown as GeoJSONFeature);
      });
    },
  });
  defectLayerGroup.addLayer(defectLayer);
};

// 获取当前地图边界
const getBounds = () => {
  if (!map) return null;
  const bounds = map.getBounds();
  return {
    minLng: bounds.getWest(),
    minLat: bounds.getSouth(),
    maxLng: bounds.getEast(),
    maxLat: bounds.getNorth(),
  };
};

watch(() => props.pipelines, renderPipelines, { deep: true });
watch(() => props.defects, renderDefects, { deep: true });
watch(() => props.pipelineOpacity, renderPipelines);
watch(() => props.defectOpacity, renderDefects);

onMounted(() => {
  initMap();
});

onBeforeUnmount(() => {
  if (map) {
    map.remove();
    map = null;
  }
});

const reloadMap = () => {
  mapError.value = false;
  mapLoaded.value = false;
  if (map) {
    map.remove();
    map = null;
  }
  initMap();
};

const fitAll = () => {
  if (!map) return;
  const bounds: L.LatLngExpression[] = [];

  if (pipelineLayerGroup) {
    pipelineLayerGroup.eachLayer((layer) => {
      if (layer instanceof L.GeoJSON) {
        const b = layer.getBounds();
        if (b.isValid()) bounds.push(b.getSouthWest(), b.getNorthEast());
      }
    });
  }

  if (defectLayerGroup) {
    defectLayerGroup.eachLayer((layer) => {
      if (layer instanceof L.GeoJSON) {
        const b = layer.getBounds();
        if (b.isValid()) bounds.push(b.getSouthWest(), b.getNorthEast());
      }
    });
  }

  if (bounds.length > 0) {
    map.fitBounds(L.latLngBounds(bounds).pad(0.1));
  }
};

const updateStyles = (options: {
  pipelineOpacity?: number;
  defectOpacity?: number;
}) => {
  if (options.pipelineOpacity !== undefined && pipelineLayer) {
    pipelineLayer.setStyle({ opacity: options.pipelineOpacity });
  }
  if (options.defectOpacity !== undefined && defectLayer) {
    defectLayer.setStyle({ fillOpacity: options.defectOpacity });
  }
};

// 当前活动的底图层
let activeTileLayer: L.TileLayer | null = null;

// 切换底图
const switchTileLayer = (layerKey: string) => {
  if (!map) return;

  // 移除当前底图
  if (activeTileLayer) {
    activeTileLayer.remove();
  }

  // 根据key选择底图
  const layerMap: Record<string, number> = {
    gaode: 0,
    'carto-light': 1,
    osm: 2,
  };

  const index = layerMap[layerKey] ?? 0;
  if (index < tileLayers.length) {
    const config = tileLayers[index];
    activeTileLayer = L.tileLayer(config.url, {
      ...config.options,
      crossOrigin: true,
    });
    activeTileLayer.addTo(map);
  }
};

defineExpose({
  map,
  getBounds,
  fitBounds: (bounds: L.LatLngBoundsExpression) => {
    if (map) map.fitBounds(bounds);
  },
  fitAll,
  updateStyles,
  switchTileLayer,
});
</script>

<style scoped>
.gis-map-container {
  position: relative;
  width: 100%;
  height: 100%;
}

.map {
  width: 100%;
  height: 100%;
}

.map-loading,
.map-error {
  position: absolute;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
  background: rgba(255, 255, 255, 0.9);
  padding: 24px 32px;
  border-radius: 12px;
  box-shadow: 0 4px 20px rgba(0, 0, 0, 0.15);
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  z-index: 1000;
}

.map-loading span,
.map-error span {
  font-size: 14px;
  color: #606266;
}

.loading-spinner {
  width: 32px;
  height: 32px;
  border: 3px solid #e4e7ed;
  border-top-color: #409eff;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.map-error {
  gap: 16px;
}
</style>
