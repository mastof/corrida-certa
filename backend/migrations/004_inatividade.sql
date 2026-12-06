-- Perda de pontos por inatividade (ver INATIVIDADE em src/domain/rules.ts).
-- inativo_desde: última atividade considerada na última cobrança;
-- semanas_cobradas: semanas dessa inatividade já descontadas (zera quando volta a participar).
alter table users add column inativo_desde timestamptz;
alter table users add column semanas_cobradas integer not null default 0;
