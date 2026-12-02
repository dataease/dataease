# hierarchyid 层次路径和祖先

> 组织树的路径构造、祖先、深度、迁移子树、排序或过滤后代时读。

层级方法区分大小写。hierarchyid::Parse(N'/2/3/') 将路径文本变成 hierarchyid，.ToString() 转回 nvarchar，hierarchyid::GetRoot() 返回根。h.GetLevel() 返回 smallint 深度，根深度为 0。h.GetAncestor(n) 向上 n 级，超出根返回 NULL。h.IsDescendantOf(parent) 返回 bit，也把节点自身视作自己的后代。
p.GetDescendant(left,right) 返回两直接子节点之间的新位置，可在无一侧边界处传 NULL。输入节点不属于 p 或次序无效会失败。h.GetReparentedValue(oldRoot,newRoot) 返回把旧前缀替换成新前缀后的层级值，未改动表中数据。例如 `SELECT hierarchyid::Parse('/2/3/').GetAncestor(1).ToString() AS ancestor_path` 返回 /2/。Read/Write 是 CLR 的二进制序列化接口。
