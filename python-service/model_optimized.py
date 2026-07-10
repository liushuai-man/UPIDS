"""
优化的管线缺陷检测模型
支持更细粒度的缺陷分类
"""

import torch
import torch.nn as nn
import torchvision.models as models
import torchvision.transforms as transforms
from PIL import Image
import numpy as np
from typing import Dict, List, Tuple, Optional

# 缺陷类别定义
DEFECT_CLASSES = {
    0: {'name': 'normal', 'label': '正常', 'description': '无缺陷管线'},
    1: {'name': 'pipeline', 'label': '管线', 'description': '管线区域'},
    2: {'name': 'crack', 'label': '裂缝', 'description': '纵向/横向裂缝'},
    3: {'name': 'corrosion', 'label': '腐蚀', 'description': '表面腐蚀'},
    4: {'name': 'fracture', 'label': '断裂', 'description': '完全断裂'},
    5: {'name': 'deformation', 'label': '变形', 'description': '管道变形'},
    6: {'name': 'leakage', 'label': '泄漏', 'description': '泄漏点'},
    7: {'name': 'joint_defect', 'label': '接口缺陷', 'description': '接口问题'},
    8: {'name': 'blockage', 'label': '堵塞', 'description': '管道堵塞'},
}

# 严重程度映射
SEVERITY_MAP = {
    'normal': 0,
    'pipeline': 0,
    'crack': 2,      # 中等
    'corrosion': 2,   # 中等
    'fracture': 5,    # 严重
    'deformation': 3, # 中等偏高
    'leakage': 4,     # 高
    'joint_defect': 2, # 中等
    'blockage': 3,    # 中等偏高
}


class PipelineDefectModel(nn.Module):
    """
    管线缺陷检测模型
    使用ResNet50作为backbone，支持多任务学习：
    1. 场景分类（管线/非管线）
    2. 缺陷分类（8类缺陷）
    3. 缺陷严重程度回归
    """
    
    def __init__(self, num_classes: int = 9, pretrained: bool = True):
        super().__init__()
        
        # 使用预训练的ResNet50作为backbone
        self.backbone = models.resnet50(pretrained=pretrained)
        
        # 移除最后的全连接层
        self.features = nn.Sequential(*list(self.backbone.children())[:-1])
        
        # 特征维度
        feature_dim = 2048
        
        # 共享特征提取层
        self.shared_fc = nn.Sequential(
            nn.Linear(feature_dim, 512),
            nn.ReLU(),
            nn.Dropout(0.3),
        )
        
        # 任务1：场景分类（管线/非管线）
        self.scene_classifier = nn.Sequential(
            nn.Linear(512, 128),
            nn.ReLU(),
            nn.Dropout(0.2),
            nn.Linear(128, 2),  # 二分类：管线/非管线
        )
        
        # 任务2：缺陷分类（9类）
        self.defect_classifier = nn.Sequential(
            nn.Linear(512, 256),
            nn.ReLU(),
            nn.Dropout(0.2),
            nn.Linear(256, num_classes),
        )
        
        # 任务3：严重程度回归（1-5级）
        self.severity_regressor = nn.Sequential(
            nn.Linear(512, 128),
            nn.ReLU(),
            nn.Dropout(0.2),
            nn.Linear(128, 1),
            nn.Sigmoid(),  # 输出0-1，乘以5得到1-5级
        )
        
    def forward(self, x: torch.Tensor) -> Tuple[torch.Tensor, torch.Tensor, torch.Tensor]:
        # 提取特征
        features = self.features(x)
        features = features.view(features.size(0), -1)
        
        # 共享特征
        shared = self.shared_fc(features)
        
        # 多任务输出
        scene_out = self.scene_classifier(shared)
        defect_out = self.defect_classifier(shared)
        severity_out = self.severity_regressor(shared) * 5  # 缩放到1-5
        
        return scene_out, defect_out, severity_out


class OptimizedPipelineAnalyzer:
    """
    优化的管线图像分析器
    支持更细粒度的缺陷检测和分类
    """
    
    def __init__(self, model_path: Optional[str] = None, device: str = None):
        """
        初始化分析器
        
        Args:
            model_path: 预训练模型路径，如果为None则使用默认模型
            device: 计算设备，'cuda'或'cpu'
        """
        if device is None:
            device = 'cuda' if torch.cuda.is_available() else 'cpu'
        
        self.device = torch.device(device)
        self.model = PipelineDefectModel(num_classes=len(DEFECT_CLASSES), pretrained=True)
        self.model.to(self.device)
        self.model.eval()
        
        # 加载预训练权重（如果有）
        if model_path:
            try:
                state_dict = torch.load(model_path, map_location=self.device)
                self.model.load_state_dict(state_dict)
                print(f"已加载模型权重: {model_path}")
            except Exception as e:
                print(f"加载模型权重失败: {e}，使用默认模型")
        
        # 图像预处理
        self.transform = transforms.Compose([
            transforms.Resize((224, 224)),
            transforms.ToTensor(),
            transforms.Normalize(
                mean=[0.485, 0.456, 0.406],
                std=[0.229, 0.224, 0.225]
            ),
        ])
        
        # 类别名称映射
        self.class_names = [DEFECT_CLASSES[i]['label'] for i in range(len(DEFECT_CLASSES))]
        self.defect_names = [DEFECT_CLASSES[i]['name'] for i in range(len(DEFECT_CLASSES))]
    
    def preprocess_image(self, image_path: str) -> torch.Tensor:
        """
        预处理图像
        
        Args:
            image_path: 图像文件路径
            
        Returns:
            预处理后的图像张量
        """
        image = Image.open(image_path).convert('RGB')
        image_tensor = self.transform(image)
        return image_tensor.unsqueeze(0).to(self.device)
    
    def analyze(self, image_path: str) -> Dict:
        """
        分析单张图像
        
        Args:
            image_path: 图像文件路径
            
        Returns:
            分析结果字典
        """
        # 预处理
        input_tensor = self.preprocess_image(image_path)
        
        # 推理
        with torch.no_grad():
            scene_out, defect_out, severity_out = self.model(input_tensor)
        
        # 解析结果
        scene_probs = torch.softmax(scene_out, dim=1)
        defect_probs = torch.softmax(defect_out, dim=1)
        
        # 场景分类结果
        scene_pred = torch.argmax(scene_probs, dim=1).item()
        scene_conf = scene_probs[0][scene_pred].item()
        
        # 缺陷分类结果
        defect_pred = torch.argmax(defect_probs, dim=1).item()
        defect_conf = defect_probs[0][defect_pred].item()
        
        # 严重程度
        severity = severity_out[0][0].item()
        severity_level = max(1, min(5, round(severity)))
        
        # 获取缺陷类型名称
        defect_name = self.defect_names[defect_pred]
        defect_label = self.class_names[defect_pred]
        
        # 判断是否为管线
        is_pipeline = scene_pred == 1
        
        # 如果不是管线，重置缺陷为"非管线"
        if not is_pipeline:
            defect_name = 'non_pipeline'
            defect_label = '非管线'
            severity_level = 0
        
        # 构建结果
        result = {
            'is_pipeline': is_pipeline,
            'scene_confidence': round(scene_conf, 4),
            'defect_type': defect_name,
            'defect_label': defect_label,
            'defect_confidence': round(defect_conf, 4),
            'severity_level': severity_level,
            'confidence_score': round(defect_conf, 4),
            'source': 'ai',
            'details': {
                'scene_probabilities': {
                    'non_pipeline': round(scene_probs[0][0].item(), 4),
                    'pipeline': round(scene_probs[0][1].item(), 4),
                },
                'defect_probabilities': {
                    self.defect_names[i]: round(defect_probs[0][i].item(), 4)
                    for i in range(len(self.defect_names))
                },
            }
        }
        
        return result
    
    def analyze_batch(self, image_paths: List[str]) -> List[Dict]:
        """
        批量分析图像
        
        Args:
            image_paths: 图像文件路径列表
            
        Returns:
            分析结果列表
        """
        results = []
        for path in image_paths:
            try:
                result = self.analyze(path)
                results.append(result)
            except Exception as e:
                results.append({
                    'error': str(e),
                    'image_path': path,
                })
        return results
    
    def get_defect_info(self, defect_type: str) -> Dict:
        """
        获取缺陷详细信息
        
        Args:
            defect_type: 缺陷类型名称
            
        Returns:
            缺陷信息字典
        """
        for cls_id, cls_info in DEFECT_CLASSES.items():
            if cls_info['name'] == defect_type:
                return cls_info
        return {'name': defect_type, 'label': defect_type, 'description': '未知缺陷'}
    
    def get_severity_label(self, level: int) -> str:
        """
        获取严重程度标签
        
        Args:
            level: 严重程度等级(1-5)
            
        Returns:
            严重程度标签
        """
        labels = {
            0: '无',
            1: '轻微',
            2: '一般',
            3: '中等',
            4: '严重',
            5: '非常严重',
        }
        return labels.get(level, '未知')


# 创建全局实例
_analyzer = None

def get_analyzer(model_path: Optional[str] = None) -> OptimizedPipelineAnalyzer:
    """
    获取分析器单例
    """
    global _analyzer
    if _analyzer is None:
        _analyzer = OptimizedPipelineAnalyzer(model_path)
    return _analyzer


def analyze_image(image_path: str) -> Dict:
    """
    分析单张图像（便捷函数）
    
    Args:
        image_path: 图像文件路径
        
    Returns:
        分析结果
    """
    analyzer = get_analyzer()
    return analyzer.analyze(image_path)


if __name__ == '__main__':
    # 测试代码
    import sys
    
    if len(sys.argv) > 1:
        image_path = sys.argv[1]
        print(f"分析图像: {image_path}")
        result = analyze_image(image_path)
        print("\n分析结果:")
        for key, value in result.items():
            if key != 'details':
                print(f"  {key}: {value}")
        print("\n详细概率:")
        if 'details' in result:
            print("  场景分类:", result['details']['scene_probabilities'])
            print("  缺陷分类:", result['details']['defect_probabilities'])
    else:
        print("用法: python model_optimized.py <image_path>")
