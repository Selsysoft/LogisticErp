INSERT INTO currency (code, name) VALUES
    ('AZN', 'Azerbaycan Manatı'),
    ('GEL', 'Gürcistan Larisi')
ON CONFLICT (code) DO NOTHING;
