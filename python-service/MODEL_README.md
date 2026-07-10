# 管线缺陷检测模型优化说明

## 模型架构

优化后的模型使用 **ResNet50** 作为 backbone，支持多任务学习：

1. **场景分类**：判断图像是否为管线（二分类）
2. **缺陷分类**：识别 8 类缺陷（多分类）
3. **严重程度回归**：预测缺陷严重程度（1-5 级）

## 缺陷类别

| ID | 类型 | 标签 | 说明 | 严重程度 |
|----|------|------|------|----------|
| 0 | normal | 正常 | 无缺陷管线 | 0 |
| 1 | pipeline | 管线 | 管线区域 | 0 |
| 2 | crack | 裂缝 | 纵向/横向裂缝 | 2 |
| 3 | corrosion | 腐蚀 | 表面腐蚀 | 2 |
| 4 | fracture | 断裂 | 完全断裂 | 5 |
| 5 | deformation | 变形 | 管道变形 | 3 |
| 6 | leakage | 泄漏 | 泄漏点 | 4 |
| 7 | joint_defect | 接口缺陷 | 接口问题 | 2 |
| 8 | blockage | 堵塞 | 管道堵塞 | 3 |

## 使用方法

### 1. 安装依赖

```bash
cd python-service
pip install -r requirements.txt
```

### 2. 基本使用

```python
from model_optimized import analyze_image, get_analyzer

# 方法1：使用便捷函数
result = analyze_image("path/to/image.jpg")
print(result)

# 方法2：获取分析器实例
analyzer = get_analyzer()
result = analyzer.analyze("path/to/image.jpg")
```

### 3. 返回结果格式

```python
{
    'is_pipeline': True,  # 是否为管线
    'scene_confidence': 0.95,  # 场景分类置信度
    'defect_type': 'crack',  # 缺陷类型
    'defect_label': '裂缝',  # 缺陷标签
    'defect_confidence': 0.87,  # 缺陷分类置信度
    'severity_level': 2,  # 严重程度（1-5）
    'confidence_score': 0.87,  # 综合置信度
    'source': 'ai',  # 来源
    'details': {
        'scene_probabilities': {
            'non_pipeline': 0.05,
            'pipeline': 0.95,
        },
        'defect_probabilities': {
            '正常': 0.02,
            '管线': 0.05,
            '裂缝': 0.87,
            '腐蚀': 0.03,
            '断裂': 0.01,
            '变形': 0.01,
            '泄漏': 0.005,
            '接口缺陷': 0.005,
            '堵塞': 0.005,
        },
    }
}
```

## 模型训练

### 1. 准备数据集

数据集结构：
```
dataset/
├── train/
│   ├── normal/
│   ├── crack/
│   ├── corrosion/
│   ├── fracture/
│   └── ...
├── val/
│   ├── normal/
│   ├── crack/
│   └── ...
└── test/
    ├── normal/
    ├── crack/
    └── ...
```

### 2. 训练脚本

```python
import torch
import torch.nn as nn
import torch.optim as optim
from torch.utils.data import DataLoader
from torchvision import datasets, transforms
from model_optimized import PipelineDefectModel

# 数据预处理
transform = transforms.Compose([
    transforms.Resize((224, 224)),
    transforms.RandomHorizontalFlip(),
    transforms.RandomRotation(10),
    transforms.ToTensor(),
    transforms.Normalize([0.485, 0.456, 0.406], [0.229, 0.224, 0.225]),
])

# 加载数据集
train_dataset = datasets.ImageFolder('dataset/train', transform=transform)
val_dataset = datasets.ImageFolder('dataset/val', transform=transform)

train_loader = DataLoader(train_dataset, batch_size=32, shuffle=True)
val_loader = DataLoader(val_dataset, batch_size=32, shuffle=False)

# 创建模型
model = PipelineDefectModel(num_classes=9, pretrained=True)
device = torch.device('cuda' if torch.cuda.is_available() else 'cpu')
model = model.to(device)

# 定义损失函数
criterion_scene = nn.CrossEntropyLoss()
criterion_defect = nn.CrossEntropyLoss()
criterion_severity = nn.MSELoss()

# 优化器
optimizer = optim.Adam(model.parameters(), lr=1e-4)
scheduler = optim.lr_scheduler.StepLR(optimizer, step_size=10, gamma=0.1)

# 训练循环
num_epochs = 50
for epoch in range(num_epochs):
    model.train()
    total_loss = 0
    
    for images, labels in train_loader:
        images = images.to(device)
        labels = labels.to(device)
        
        # 前向传播
        scene_out, defect_out, severity_out = model(images)
        
        # 计算损失（这里需要根据实际标签调整）
        loss_scene = criterion_scene(scene_out, labels_scene)
        loss_defect = criterion_defect(defect_out, labels_defect)
        loss_severity = criterion_severity(severity_out, labels_severity)
        
        # 总损失
        loss = loss_scene + loss_defect + loss_severity
        
        # 反向传播
        optimizer.zero_grad()
        loss.backward()
        optimizer.step()
        
        total_loss += loss.item()
    
    # 学习率调度
    scheduler.step()
    
    print(f"Epoch [{epoch+1}/{num_epochs}], Loss: {total_loss/len(train_loader):.4f}")
    
    # 保存模型
    if (epoch + 1) % 10 == 0:
        torch.save(model.state_dict(), f'model_epoch_{epoch+1}.pth')
```

## 数据集推荐

### 公开数据集

1. **RDD2022** - 道路缺陷数据集
   - 包含裂缝、坑洞等多种缺陷
   - 下载: https://doi.org/10.1016/j.dib.2023.109129

2. **CODEBRIM** - 混凝土缺陷数据集
   - 包含裂缝、腐蚀等缺陷
   - 适合管线缺陷检测

3. **Magnetic Tile Surface Defects** - 磁砖表面缺陷
   - 包含多种表面缺陷类型

### 自定义数据集

1. 从实际管线检测中收集图像
2. 使用数据增强扩充数据集：
   - 旋转、翻转
   - 亮度、对比度调整
   - 裁剪、缩放
   - 添加噪声

## 性能优化

### 1. 模型量化

```python
# 动态量化
quantized_model = torch.quantization.quantize_dynamic(
    model, {nn.Linear}, dtype=torch.qint8
)
```

### 2. 模型剪枝

```python
import torch.nn.utils.prune as prune

# 对线性层进行剪枝
prune.l1_unstructured(model.shared_fc[0], name='weight', amount=0.3)
```

### 3. ONNX 导出

```python
# 导出为ONNX格式
dummy_input = torch.randn(1, 3, 224, 224).to(device)
torch.onnx.export(
    model,
    dummy_input,
    "pipeline_defect_model.onnx",
    export_params=True,
    opset_version=11,
    do_constant_folding=True,
)
```

## 部署建议

### 1. 使用 ONNX Runtime

```python
import onnxruntime as ort

# 加载ONNX模型
session = ort.InferenceSession("pipeline_defect_model.onnx")

# 推理
result = session.run(None, {"input": input_array})
```

### 2. 使用 TensorRT（NVIDIA GPU）

```bash
# 转换为TensorRT格式
trtexec --onnx=pipeline_defect_model.onnx --saveEngine=pipeline_defect_model.trt
```

### 3. 使用 TorchServe

```bash
# 打包模型
torch-model-archiver --model-name pipeline_defect --version 1.0 \
    --model-file model_optimized.py \
    --serialized-file model_epoch_50.pth \
    --handler image_classifier

# 启动服务
torchserve --start --model-store model_store --models pipeline_defect=pipeline_defect.mar
```

## 常见问题

### Q1: 如何提高模型精度？

1. 增加训练数据量
2. 使用更强的数据增强
3. 调整模型结构（如使用更深的网络）
4. 使用集成学习

### Q2: 如何处理类别不平衡？

1. 使用加权交叉熵损失
2. 使用过采样/欠采样
3. 使用Focal Loss

### Q3: 如何加速推理？

1. 使用模型量化
2. 使用ONNX Runtime
3. 使用TensorRT（NVIDIA GPU）
4. 批量推理

## 联系方式

如有问题，请联系开发团队。
