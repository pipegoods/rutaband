#!/usr/bin/env python3
"""Copia la clave de TU pulsera desde un registro de Mi Fitness a la versión de depuración de RutaBand.

Uso: python3 scripts/load-band-key.py ruta/al/registro.zip
La clave nunca se muestra. Al abrirse, la app la cifra con Android Keystore y borra la copia temporal.
"""
import re
import subprocess
import sys
import zipfile

PATTERN = re.compile(rb'(?i)encrypt_?key\W{1,6}([0-9a-f]{32})\b')

with zipfile.ZipFile(sys.argv[1]) as log:
    keys = {match.lower() for name in log.namelist() for match in PATTERN.findall(log.read(name))}
if len(keys) != 1:
    sys.exit(f'Se esperaba una sola clave y hay {len(keys)}. Genera el registro con una sola pulsera vinculada.')
subprocess.run(['adb', 'shell', "run-as co.rutaband.app sh -c 'mkdir -p files; cat > files/band-key.txt'"],
               input=keys.pop(), check=True)
print('Clave copiada. Abre RutaBand para cifrarla.')
