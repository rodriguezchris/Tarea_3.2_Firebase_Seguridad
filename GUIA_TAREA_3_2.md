# Tarea 3.2 — Seguridad, FCM y Crashlytics

## 1. Aplicar los cambios

Paquete de archivos modificados basado en la rama `main` de `PMovil1/Tarea_3.1_Firebase_Realtime_Database`, no es un proyecto completo. Conserva todos los archivos del proyecto original que no aparecen en este paquete. No se modificó el repositorio remoto ni la consola de Firebase.

1. Abre la carpeta local de la Tarea 3.1. Comprueba que tus cambios anteriores estén guardados (`git status`).
2. Crea una rama: `git switch -c tarea-3.2-seguridad-firebase`.
3. Extrae el ZIP y copia su contenido dentro de la raíz de esa carpeta (donde está `settings.gradle.kts`), aceptando reemplazar los archivos que coinciden. No borres la carpeta `app` original ni sus otros archivos.
4. Abre el proyecto en Android Studio y ejecuta Sync Project with Gradle Files. Se conserva el BoM Firebase 33.7.0 y la configuración Android original, y se añade el plugin Crashlytics 3.0.8.
5. Comprueba que `app/google-services.json` pertenece al proyecto Firebase de la Tarea 3.1. La URL de Realtime Database se conserva en `EmployeeMessagingService.kt`. Si usas un proyecto Firebase nuevo, registra la app `com.example.tarea31_firebase`, sustituye `google-services.json` y actualiza esa URL a la de la nueva instancia.

No se ha compilado ni ejecutado en un dispositivo desde este entorno; se ha comprobado la sintaxis JSON/XML y revisado el código. Las pruebas de consola y del teléfono deben realizarse realmente.

## 2. Configurar Firebase Console

En https://console.firebase.google.com/ abre el proyecto que corresponde a `google-services.json`.

- Authentication > Sign-in method > Email/Password: habilita Email/Password (no hace falta activar el enlace por correo). Guarda.
- Realtime Database > Data: exporta los datos anteriores como respaldo antes de cambiar las reglas. No borres información de otros compañeros.
- Realtime Database > Rules: copia todo `database.rules.json` y pulsa Publish. Si hay datos/nodos usados por otros proyectos, revisa con el equipo antes de sustituir las reglas. Las reglas incluidas cierran todos los nodos no autorizados.
- Crashlytics: abre el panel, selecciona la aplicación Android correspondiente y sigue la configuración inicial si la pide.
- Cloud Messaging: el token se obtiene al autenticar. No necesitas una API C# para esta tarea.

Los registros anteriores sin `uid` son visibles para usuarios autenticados, pero no son editables/eliminables desde el cliente. No se les asigna un dueño de manera automática. Si realmente necesitas editarlos, el administrador debe asignar los UID correctos después de comprobar quién creó cada registro. Para la demostración, crea empleados ficticios nuevos.

## 3. Probar la app con dos cuentas

1. Ejecuta la variante debug en el teléfono con Google Play Services e Internet.
2. Crea una cuenta A de prueba. Acepta el permiso de notificaciones Android 13+.
3. Crea un empleado ficticio con todos sus campos. Ejemplo: Ana López, Analista, Finanzas, 15000, fecha 01/12/2026, ana@example.com, teléfono 99999999.
4. Confirma en Realtime Database > Data que `/empleados/<id>/uid` es el UID de A. Comprueba que el salario es número y no texto. Comprueba `/usuarios/<UID_A>/fcmToken`.
5. Edita el registro desde A y comprueba que se guarda. Cierra sesión. Registra una cuenta B distinta.
6. Desde B abre el empleado de A, modifica su puesto y pulsa Guardar. La app debe mostrar que Firebase denegó el acceso. Intenta también eliminarlo si deseas. No deben persistir los cambios. El botón de edición queda disponible deliberadamente para demostrar la denegación del servidor.
7. Crea un empleado desde B, edítalo y elimínalo para comprobar los permisos propios. Conserva el empleado de A para las pruebas del Playground.

## 4. Rules Playground — matriz de evidencias

En Realtime Database > Rules > Rules Playground, elige el tipo de operación (read/write), la ruta y la autenticación. Para autenticación por contraseña selecciona el proveedor correspondiente y escribe el UID real obtenido de Authentication > Users. No uses correos como UID.

Usa `/empleados/<ID_A>` de un empleado real de prueba creado por A. Los datos de una simulación de escritura deben ser JSON válidos. Las simulaciones no guardan los cambios. Prueba con reglas publicadas y con un empleado válido que ya exista.

| Caso | Operación y ruta | Auth | Valor de prueba | Esperado |
| --- | --- | --- | --- | --- |
| R1 | read `/empleados` | UID A | — | Permitido |
| R2 | read `/empleados` | sin autenticación | — | Denegado |
| R3 | write `/empleados/<ID_A>/nombre` | UID A | `"Ana"` | Permitido |
| R4 | write misma ruta | UID B | `"Otro"` | Denegado |
| R5 | write `/empleados/<ID_A>` | UID A | `null` | Permitido (borrado simulado) |
| R6 | write misma ruta | UID B | `null` | Denegado |
| R7 | write `/empleados/<ID_A>/nombre` | UID A | `"Ana"` | Permitido |
| R8 | write misma ruta | UID A | `""` | Denegado |
| R9 | write misma ruta | UID A | cadena de 61 caracteres | Denegado |
| R10 | write misma ruta | UID A | `123` | Denegado |
| R11 | write `/empleados/<ID_A>/correo` | UID A | `"ana@example.com"` | Permitido |
| R12 | write misma ruta | UID A | `"ana-sin-arroba"` | Denegado |
| R13 | write `/empleados/<ID_A>/salario` | UID A | `15000` | Permitido |
| R14 | write misma ruta | UID A | `0` | Denegado |
| R15 | write misma ruta | UID A | `"15000"` | Denegado |
| R16 | write `/empleados/<ID_A>/uid` | UID A | UID B como cadena | Denegado |
| R17 | read `/usuarios/<UID_A>` | UID A | — | Permitido |
| R18 | read misma ruta | UID B | — | Denegado |

Prueba también creación en una ruta nueva `/empleados/prueba-playground` con UID A y este objeto (sustituye UID_A por el UID real):

```json
{"uid":"UID_A","nombre":"Ana","correo":"ana@example.com","salario":15000}
```

Debe permitirse con UID A y denegarse con UID B o sin autenticación. Para la entrega, captura los pares permitidos/denegados de lectura, dueño, borrado, nombre, correo y salario, además del intento de cambiar el UID. No publiques tokens FCM ni contraseñas en imágenes públicas.

## 5. FCM — notificación real

Con sesión iniciada en el teléfono y conexión a Internet:

1. Realtime Database > Data > usuarios > UID de tu cuenta > fcmToken: copia el token (no lo pegues en el README).
2. Firebase Console > Messaging / Cloud Messaging: crea una notificación de prueba. Título: `Directorio de empleados`; texto: `Notificación de prueba Tarea 3.2`.
3. Pulsa Send test message / Enviar mensaje de prueba e introduce el token. Envía. Prueba con la app abierta para comprobar `EmployeeMessagingService.onMessageReceived`, y opcionalmente en segundo plano para comprobar la entrega del sistema.
4. Toma una captura real de la notificación del teléfono.

La app usa un token por cuenta (suficiente para esta demostración de un dispositivo por usuario). Al cerrar sesión intenta retirarlo antes de salir; si no hay conexión, la retirada puede no completarse. No envíes información privada en el texto de las notificaciones; los mensajes de notificación en segundo plano pueden mostrarse por el sistema aunque la app no tenga sesión. Si cambias de dispositivo o sesión, copia el token vigente.

## 6. Crashlytics — prueba real

1. Con sesión iniciada, toca `Pruebas` en el directorio (solo aparece en compilación debug).
2. Toca `Error no fatal`. Ejecuta `log()` y `recordException()`; la app permanece abierta.
3. Abre `Pruebas` de nuevo, pulsa `Provocar fallo`. Se lanza una RuntimeException intencional que cierra la app.
4. Abre de nuevo la aplicación con Internet, para que Crashlytics envíe el reporte pendiente. Si no aparece, verifica la configuración, el proyecto y los logs; el panel puede tardar varios minutos.
5. En Firebase Console > Crashlytics, abre los eventos `Error no fatal Tarea 3.2` y `Fallo de prueba Tarea 3.2`. Captura el informe y los logs/UID si están disponibles. No se envía correo ni contraseña. Los errores no fatales se envían normalmente cuando la app se vuelve a iniciar.

## 7. Git y video

Desde la raíz del proyecto:

```powershell
git status
git add app/build.gradle.kts build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java/com/example/tarea31_firebase/Employee.kt app/src/main/java/com/example/tarea31_firebase/EmployeeDirectoryViewModel.kt app/src/main/java/com/example/tarea31_firebase/MainActivity.kt app/src/main/java/com/example/tarea31_firebase/AuthScreen.kt app/src/main/java/com/example/tarea31_firebase/EmployeeMessagingService.kt database.rules.json firebase.json
git commit -m "Agrega autenticacion, reglas de seguridad, FCM y Crashlytics"
git push -u origin tarea-3.2-seguridad-firebase
```

Si desean una repo separada para la entrega, creen una nueva repo o fork con el equipo y suban la rama allí. No sobrescribas main de la tarea anterior sin acordarlo. La URL que entregues debe permitir al profesor ver el código de la rama nueva.

Guion del video (máximo 4 min):

- 0:00–0:45: mostrar login, registro/cierre e inicio con A.
- 0:45–1:15: crear o editar empleado propio, mostrar uid en Firebase.
- 1:15–2:00: cerrar sesión, entrar con B e intentar editar el registro de A, mostrar el rechazo.
- 2:00–2:40: mostrar FCM y la notificación real recibida.
- 2:40–3:45: error no fatal, fallo de prueba, reapertura, mostrar reporte real ya recibido en Firebase.

Prepara los reportes de Crashlytics antes de grabar, para que el video no dependa del tiempo de llegada de un evento nuevo. No muestres contraseñas ni tokens completos.

## Referencias oficiales

- https://firebase.google.com/docs/auth/android/password-auth
- https://firebase.google.com/docs/database/security/rules-conditions
- https://firebase.google.com/docs/database/security/regex
- https://firebase.google.com/docs/cloud-messaging/android/get-started
- https://firebase.google.com/docs/crashlytics/android/get-started
- https://firebase.google.com/docs/crashlytics/android/customize-crash-reports
