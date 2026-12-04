-- Tras inicializar JPA, conserva los administradores del esquema anterior.
DO '
BEGIN
    IF to_regclass(''user_roles'') IS NOT NULL THEN
        UPDATE users SET admin = true
        WHERE id IN (SELECT user_id FROM user_roles WHERE role = ''ADMIN'');
        DROP TABLE user_roles;
    END IF;
END
';

-- Los identificadores anteriores guardaban el UUID directamente.
DELETE FROM refresh_tokens WHERE length(token) = 36;

-- Semilla idempotente: se repite en cada arranque, así que no duplica usuarios.
-- Las contraseñas van cifradas con BCrypt (deivi123, ana123, joel123, pepe123).
INSERT INTO users (username, password, email, elo, wins, losses, created_at, admin) VALUES
    ('deivi', '{bcrypt}$2a$10$7OTp2A6MZP5OTS2rGGHUT.QrsYGC36mVFmbMPnkEnOnkSH4EGyXaC', 'deivi@usc.gal', 1500, 0, 0, NOW(), true),
    ('ana', '{bcrypt}$2a$10$cmb8vf2TasBGLqG5q00FO.6eDo36YY9vsIsYUjFpkw9LMW.a8R5/O', 'ana@usc.gal', 1500, 0, 0, NOW(), false),
    ('joel', '{bcrypt}$2a$10$0RFl.PIBFCgHReNl/XVHuelFwM5f77upejyBN.vJtFXNB3rUPqoZ6', 'joel@usc.gal', 1500, 0, 0, NOW(), false),
    ('pepe', '{bcrypt}$2a$10$CFWbPjrIq0Cir0spg.zhBuBU4zcqFrimGchUTrs71soUXr6fiMRcu', NULL, 1500, 0, 0, NOW(), false)
ON CONFLICT (username) DO NOTHING;

-- Bases de datos anteriores a la seguridad guardaban la contraseña en texto plano:
-- se marcan como {noop} y se re-cifran con BCrypt en el siguiente login.
UPDATE users SET password = '{noop}' || password WHERE password NOT LIKE '{%';
