package br.com.minhastarefas;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;

public class DataTest {
    @Test
    public void dataTexto() {
        Calendar hoje = Calendar.getInstance();
        hoje.clear();
        hoje.set(2026, Calendar.DECEMBER, 31);
        assertEquals("2026-12-31", MainActivity.iso(hoje));
        assertEquals("HOJE, 31/12/2026", MainActivity.dataTexto("2026-12-31", hoje));
        assertEquals("AMANHÃ, 01/01/2027", MainActivity.dataTexto("2027-01-01", hoje));
        assertEquals("sábado, 02/01/2027", MainActivity.dataTexto("2027-01-02", hoje));
    }
}
