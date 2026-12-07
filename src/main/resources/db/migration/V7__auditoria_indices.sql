-- Consulta da auditoria: mais recentes primeiro, por usuario e por acao
CREATE INDEX idx_auditoria_data_hora ON auditoria (data_hora DESC);
CREATE INDEX idx_auditoria_usuario ON auditoria (usuario_id);
