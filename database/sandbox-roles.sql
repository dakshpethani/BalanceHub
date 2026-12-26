\getenv app BH_APP
\getenv migration BH_MIGRATION
CREATE ROLE balancehub_app LOGIN PASSWORD :'app';
CREATE ROLE balancehub_migration LOGIN PASSWORD :'migration';
\i /prepare.sql
