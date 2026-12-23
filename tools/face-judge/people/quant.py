"""quant.py <in.onnx> <out.onnx>: the large multiplications in 8 bits, each row with its own scale; the rest stays as it is"""
import sys,os
from onnxruntime.quantization import quantize_dynamic,QuantType
from onnxruntime.quantization.shape_inference import quant_pre_process
t=sys.argv[2]+'.pre'; quant_pre_process(sys.argv[1],t,skip_symbolic_shape=True)
quantize_dynamic(t,sys.argv[2],per_channel=True,reduce_range=False,weight_type=QuantType.QInt8,op_types_to_quantize=['MatMul','Gemm'],extra_options={'MatMulConstBOnly':True}); os.remove(t); print('%.1f MB'%(os.path.getsize(sys.argv[2])/1e6))
