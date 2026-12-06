-- Assinaturas do Pro pela Google Play. O token da compra é único: a mesma
-- assinatura não libera duas contas.
create table if not exists subscriptions (
  purchase_token  text primary key,
  user_id         uuid not null references users (id) on delete cascade,
  product_id      text not null,
  base_plan       text,
  offer_id        text,
  state           text not null,
  in_trial        boolean not null default false,
  auto_renew      boolean,
  expires_at      timestamptz,
  test_purchase   boolean not null default false,
  acknowledged    boolean not null default false,
  verified_at     timestamptz not null,
  created_at      timestamptz not null
);
create index if not exists subscriptions_user on subscriptions (user_id, expires_at desc);

