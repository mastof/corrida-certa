-- Correções da revisão de segurança.

-- Pro por cortesia na própria coluna: a sincronização da Play não apaga mais a
-- cortesia. pro_until/pro_source continuam sendo o Pro que vale (o maior dos dois).
alter table users add column if not exists cortesia_until timestamptz;
update users set cortesia_until = pro_until where pro_source = 'cortesia' and cortesia_until is null;

-- 2FA do painel: último passo de 30 s usado (o mesmo código não entra duas vezes).
alter table admins add column if not exists totp_last_step bigint;

-- Avaliação escondida pelo administrador continua escondida se o autor refizer.
alter table reviews add column if not exists hidden_by_admin boolean not null default false;

-- Excluir conta apaga também o lugar de onde a pessoa informou.
alter table contributions alter column reporter_lat drop not null;
alter table contributions alter column reporter_lng drop not null;
