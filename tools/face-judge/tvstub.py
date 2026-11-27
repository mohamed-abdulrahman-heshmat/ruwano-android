"""timm wants torchvision only for dataset/transform helpers we do not use; this prevents its import."""
import sys, types, importlib.abc, importlib.machinery
import enum
import torch.nn as nn


class InterpolationMode(enum.Enum):
    NEAREST = "nearest"
    NEAREST_EXACT = "nearest-exact"
    BILINEAR = "bilinear"
    BICUBIC = "bicubic"
    BOX = "box"
    HAMMING = "hamming"
    LANCZOS = "lanczos"


class _Meta(type):
    def __getattr__(cls, n):
        if n.startswith("__"):
            raise AttributeError(n)
        return 0


class _Dummy(metaclass=_Meta):
    def __init__(self, *a, **k): pass


class _Mod(types.ModuleType):
    __path__ = []

    def __getattr__(self, n):
        if n.startswith("__"):
            raise AttributeError(n)
        if n == "InterpolationMode":
            return InterpolationMode
        if n == "FrozenBatchNorm2d":
            return nn.BatchNorm2d
        return _Dummy


class _Finder(importlib.abc.MetaPathFinder, importlib.abc.Loader):
    def find_spec(self, name, path, target=None):
        if name == "torchvision" or name.startswith("torchvision."):
            return importlib.machinery.ModuleSpec(name, self, is_package=True)

    def create_module(self, spec):
        return _Mod(spec.name)

    def exec_module(self, module):
        pass


sys.meta_path.insert(0, _Finder())
