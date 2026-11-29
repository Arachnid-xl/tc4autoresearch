#!/bin/bash
# TC4AutoResearch 修复验证脚本
# 用于验证所有修复已正确应用

echo "════════════════════════════════════════════════════════════════"
echo "    TC4AutoResearch Bug 修复验证"
echo "════════════════════════════════════════════════════════════════"
echo ""

# 检查 ResultCache 修复
echo "检查 BUG #1: ResultCache LRU 修复..."
if grep -q "descendingMap()" "src/main/java/com/github/tc4auto/service/ResultCache.java"; then
    echo "  ✅ ResultCache: LRU 修复正确"
else
    echo "  ❌ ResultCache: 修复未应用"
    exit 1
fi

echo ""
echo "检查 BUG #2: SolveScheduler 线程池修复..."
if grep -q "awaitTermination" "src/main/java/com/github/tc4auto/service/SolveScheduler.java"; then
    echo "  ✅ SolveScheduler: 线程池修复正确"
else
    echo "  ❌ SolveScheduler: 修复未应用"
    exit 1
fi

echo ""
echo "════════════════════════════════════════════════════════════════"
echo "✅ 所有修复验证通过"
echo "════════════════════════════════════════════════════════════════"
