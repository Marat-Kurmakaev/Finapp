\set ON_ERROR_STOP on

-- Recreate database (psql script)
SELECT pg_terminate_backend(pid)
FROM pg_stat_activity
WHERE datname = 'finapp_db'
  AND pid <> pg_backend_pid();

DROP DATABASE IF EXISTS finapp_db;
CREATE DATABASE finapp_db;

\connect finapp_db

-- =====================
-- customers
-- =====================
CREATE TABLE customers (
  id          BIGSERIAL PRIMARY KEY,
  first_name  VARCHAR(255) NOT NULL,
  last_name   VARCHAR(255) NOT NULL,
  email       VARCHAR(255) NOT NULL,
  phone       VARCHAR(255) NULL,
  address     VARCHAR(255) NULL,
  created_at  TIMESTAMPTZ  NULL DEFAULT now(),
  CONSTRAINT customers_first_name_chk CHECK (length(trim(first_name)) > 0),
  CONSTRAINT customers_last_name_chk  CHECK (length(trim(last_name)) > 0),
  CONSTRAINT customers_email_chk      CHECK (length(trim(email)) > 0)
);

-- JPA has unique=true on email; additionally enforce case-insensitive uniqueness
ALTER TABLE customers ADD CONSTRAINT customers_email_uniq UNIQUE (email);
CREATE UNIQUE INDEX ux_customers_email_lower ON customers (lower(email));

-- =====================
-- accounts (owned by customer; owner is immutable)
-- =====================
CREATE TABLE accounts (
  id          BIGSERIAL PRIMARY KEY,
  customer_id BIGINT       NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
  code        VARCHAR(16)  NOT NULL UNIQUE,
  name        VARCHAR(255) NOT NULL,
  currency    VARCHAR(3)   NOT NULL,
  status      VARCHAR(255) NOT NULL DEFAULT 'ACTIVE',
  created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
  CONSTRAINT accounts_currency_chk CHECK (currency ~ '^[A-Z]{3}$'),
  CONSTRAINT accounts_code_chk     CHECK (code ~ '^[A-Z0-9_]{2,16}$'),
  CONSTRAINT accounts_status_chk   CHECK (status IN ('ACTIVE','BLOCKED','CLOSED')),
  CONSTRAINT accounts_name_chk     CHECK (length(trim(name)) > 0)
);

CREATE INDEX idx_accounts_customer ON accounts(customer_id);

-- Prevent changing account owner (DB-level guarantee)
CREATE OR REPLACE FUNCTION prevent_account_owner_change()
RETURNS trigger AS $$
BEGIN
  IF NEW.customer_id IS DISTINCT FROM OLD.customer_id THEN
    RAISE EXCEPTION 'Account owner is immutable';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_accounts_owner_immutable
BEFORE UPDATE OF customer_id ON accounts
FOR EACH ROW EXECUTE FUNCTION prevent_account_owner_change();

-- =====================
-- portfolios (owned by customer; owner is immutable)
-- =====================
CREATE TABLE portfolios (
  id           BIGSERIAL PRIMARY KEY,
  customer_id  BIGINT        NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
  total_value  NUMERIC(14,2) NOT NULL DEFAULT 0.00,
  last_updated TIMESTAMPTZ   NULL
);

CREATE INDEX idx_portfolios_customer ON portfolios(customer_id);

-- Prevent changing portfolio owner (DB-level guarantee)
CREATE OR REPLACE FUNCTION prevent_portfolio_owner_change()
RETURNS trigger AS $$
BEGIN
  IF NEW.customer_id IS DISTINCT FROM OLD.customer_id THEN
    RAISE EXCEPTION 'Portfolio owner is immutable';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_portfolios_owner_immutable
BEFORE UPDATE OF customer_id ON portfolios
FOR EACH ROW EXECUTE FUNCTION prevent_portfolio_owner_change();

-- =====================
-- stocks (bound to portfolio; portfolio is immutable)
-- =====================
CREATE TABLE stocks (
  id                   BIGSERIAL PRIMARY KEY,
  portfolio_id         BIGINT        NOT NULL REFERENCES portfolios(id) ON DELETE CASCADE,
  stock_symbol         VARCHAR(255)  NOT NULL,
  company_name         VARCHAR(255)  NOT NULL,
  market_price         NUMERIC(14,2) NOT NULL,
  quantity             INTEGER       NOT NULL,
  previous_month_price NUMERIC(14,2) NULL,
  CONSTRAINT stocks_symbol_chk   CHECK (length(trim(stock_symbol)) > 0),
  CONSTRAINT stocks_company_chk  CHECK (length(trim(company_name)) > 0),
  CONSTRAINT stocks_quantity_chk CHECK (quantity >= 0)
);

CREATE INDEX idx_stocks_portfolio ON stocks(portfolio_id);
CREATE INDEX idx_stocks_symbol ON stocks(stock_symbol);

-- Prevent moving a stock between portfolios (DB-level guarantee)
CREATE OR REPLACE FUNCTION prevent_stock_portfolio_change()
RETURNS trigger AS $$
BEGIN
  IF NEW.portfolio_id IS DISTINCT FROM OLD.portfolio_id THEN
    RAISE EXCEPTION 'Stock portfolio is immutable';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_stocks_portfolio_immutable
BEFORE UPDATE OF portfolio_id ON stocks
FOR EACH ROW EXECUTE FUNCTION prevent_stock_portfolio_change();

-- =====================
-- investments (bound to account; customer must match account owner)
-- =====================
CREATE TABLE investments (
  id                BIGSERIAL PRIMARY KEY,
  customer_id        BIGINT        NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
  account_id         BIGINT        NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  investment_type    VARCHAR(255)  NOT NULL,
  investment_amount  NUMERIC(14,2) NOT NULL,
  start_date         DATE          NULL,
  status             VARCHAR(255)  NOT NULL DEFAULT 'ACTIVE',
  current_value      NUMERIC(14,2) NOT NULL,
  CONSTRAINT investments_type_chk   CHECK (length(trim(investment_type)) > 0),
  CONSTRAINT investments_status_chk CHECK (status IN ('ACTIVE','PAUSED','CLOSED'))
);

CREATE INDEX idx_investments_customer ON investments(customer_id);
CREATE INDEX idx_investments_account ON investments(account_id);

-- Ensure investment.customer_id equals account.customer_id (DB-level guarantee)
CREATE OR REPLACE FUNCTION ensure_investment_owner_matches_account()
RETURNS trigger AS $$
DECLARE
  acc_owner BIGINT;
BEGIN
  SELECT customer_id INTO acc_owner FROM accounts WHERE id = NEW.account_id;
  IF acc_owner IS NULL THEN
    RAISE EXCEPTION 'Account % not found or has no owner', NEW.account_id;
  END IF;
  IF NEW.customer_id IS DISTINCT FROM acc_owner THEN
    RAISE EXCEPTION 'Investment customer_id must match account owner';
  END IF;
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_investments_owner_match
BEFORE INSERT OR UPDATE OF customer_id, account_id ON investments
FOR EACH ROW EXECUTE FUNCTION ensure_investment_owner_matches_account();

-- =====================
-- transactions
-- =====================
CREATE TABLE transactions (
  id          BIGSERIAL PRIMARY KEY,
  account_id  BIGINT        NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  ts          TIMESTAMPTZ   NOT NULL,
  type        VARCHAR(255)  NOT NULL,
  amount      NUMERIC(14,2) NOT NULL,
  category    VARCHAR(255)  NOT NULL,
  note        VARCHAR(255)  NULL,
  created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
  CONSTRAINT tx_type_chk     CHECK (type IN ('DEPOSIT','WITHDRAWAL','TRANSFER','PURCHASE','SALE')),
  CONSTRAINT tx_category_chk CHECK (length(trim(category)) > 0)
);

CREATE INDEX idx_tx_account_ts ON transactions(account_id, ts DESC);
CREATE INDEX idx_tx_ts ON transactions(ts DESC);
CREATE INDEX idx_tx_category ON transactions(category);
CREATE INDEX idx_tx_type ON transactions(type);

-- =====================
-- Seed data (demo)
-- =====================
INSERT INTO customers(first_name, last_name, email)
VALUES ('Demo', 'User', 'demo@example.com')
ON CONFLICT (email) DO NOTHING;

INSERT INTO accounts(customer_id, code, name, currency, status)
SELECT id, 'CASH', 'Наличные', 'RUB', 'ACTIVE'
FROM customers
WHERE email = 'demo@example.com'
ON CONFLICT (code) DO NOTHING;

-- Create a demo portfolio for demo user
INSERT INTO portfolios(customer_id, total_value, last_updated)
SELECT id, 0.00, now()
FROM customers
WHERE email = 'demo@example.com'
ON CONFLICT DO NOTHING;
