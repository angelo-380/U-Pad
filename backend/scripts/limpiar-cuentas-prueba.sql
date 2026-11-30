UPDATE usuarios SET organizacionId = NULL WHERE organizacionId IN (SELECT id FROM organizaciones WHERE propietarioId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')) AND NOT (email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
UPDATE rutinas SET organizacionId = NULL WHERE organizacionId IN (SELECT id FROM organizaciones WHERE propietarioId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')) AND creadoPor NOT IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM notificaciones WHERE padreId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM cumplimientos WHERE padreId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM solicitudes_permiso WHERE padreId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM solicitudes_retiro WHERE tutorId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM device_parents WHERE parent_id IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM child_devices WHERE parent_id IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM pairing_codes WHERE parent_id IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM rutinas WHERE creadoPor IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM login_lockouts WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test'
DELETE FROM organizaciones WHERE propietarioId IN (SELECT id FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test')
DELETE FROM usuarios WHERE email LIKE 'test\_k6\_%@upad.cloud' ESCAPE '\' OR email LIKE '%@carga.upad.test'
