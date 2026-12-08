-- MySQL only: the administrator journal can be appended to but never changed or deleted.
CREATE TRIGGER admin_logs_no_update BEFORE UPDATE ON admin_logs FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'auditImmutable';
CREATE TRIGGER admin_logs_no_delete BEFORE DELETE ON admin_logs FOR EACH ROW
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'auditImmutable';
