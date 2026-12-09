-- Preferencias de interface do usuario (sidebar recolhida, tema...), para valerem em qualquer navegador.
ALTER TABLE usuario ADD COLUMN preferencias jsonb NOT NULL DEFAULT '{}'::jsonb;
