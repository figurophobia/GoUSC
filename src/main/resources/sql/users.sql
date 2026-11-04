-- Semilla idempotente: se repite en cada arranque, así que no duplica usuarios.
-- Las contraseñas van cifradas con BCrypt (deivi123, ana123, joel123, pepe123).
INSERT INTO users (username, password, email, elo, wins, losses, created_at) VALUES
    ('deivi', '{bcrypt}$2a$10$7OTp2A6MZP5OTS2rGGHUT.QrsYGC36mVFmbMPnkEnOnkSH4EGyXaC', 'deivi@usc.gal', 1500, 0, 0, NOW()),
    ('ana', '{bcrypt}$2a$10$cmb8vf2TasBGLqG5q00FO.6eDo36YY9vsIsYUjFpkw9LMW.a8R5/O', 'ana@usc.gal', 1500, 0, 0, NOW()),
    ('joel', '{bcrypt}$2a$10$0RFl.PIBFCgHReNl/XVHuelFwM5f77upejyBN.vJtFXNB3rUPqoZ6', 'joel@usc.gal', 1500, 0, 0, NOW()),
    ('pepe', '{bcrypt}$2a$10$CFWbPjrIq0Cir0spg.zhBuBU4zcqFrimGchUTrs71soUXr6fiMRcu', NULL, 1500, 0, 0, NOW())
ON CONFLICT (username) DO NOTHING;

-- Bases de datos anteriores a la seguridad guardaban la contraseña en texto plano:
-- se marcan como {noop} y se re-cifran con BCrypt en el siguiente login.
UPDATE users SET password = '{noop}' || password WHERE password NOT LIKE '{%';

-- Todos los usuarios tienen el rol USER; deivi además es ADMIN.
INSERT INTO user_roles (user_id, role)
SELECT u.id, 'USER' FROM users u
WHERE NOT EXISTS (SELECT 1 FROM user_roles r WHERE r.user_id = u.id AND r.role = 'USER');

INSERT INTO user_roles (user_id, role)
SELECT u.id, 'ADMIN' FROM users u
WHERE u.username = 'deivi'
  AND NOT EXISTS (SELECT 1 FROM user_roles r WHERE r.user_id = u.id AND r.role = 'ADMIN');
