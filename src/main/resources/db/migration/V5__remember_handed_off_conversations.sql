-- Hội thoại đã kết thúc không còn cho biết nó từng được chuyển cho nhân viên hay chưa, nên phải đánh dấu riêng
ALTER TABLE conversations ADD COLUMN handed_off BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE conversations SET handed_off = TRUE
WHERE status IN ('WAITING', 'ASSIGNED') OR assigned_to IS NOT NULL;
