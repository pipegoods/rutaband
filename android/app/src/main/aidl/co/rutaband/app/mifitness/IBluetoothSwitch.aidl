package co.rutaband.app.mifitness;

interface IBluetoothSwitch {
    // Código que Shizuku reserva para cerrar el proceso.
    void destroy() = 16777114;
    boolean setAllowed(boolean allowed) = 1;
}
