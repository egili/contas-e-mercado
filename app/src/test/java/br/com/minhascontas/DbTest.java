package br.com.minhascontas;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DbTest {
    @Test
    public void centavos() {
        assertEquals(4590, Db.centavos("45,90"));
        assertEquals(4590, Db.centavos("45.90"));
        assertEquals(4590, Db.centavos("45,9"));
        assertEquals(150, Db.centavos("1.5"));
        assertEquals(150000, Db.centavos("1.500"));
        assertEquals(150050, Db.centavos("1.500,50"));
        assertEquals(-1, Db.centavos(""));
        assertEquals(-1, Db.centavos("1,2,3"));
    }

    @Test
    public void somar() {
        assertEquals(3000, Db.somar(java.util.Arrays.asList("10", "10,00", "10.00")));
        assertEquals(1050, Db.somar(java.util.Arrays.asList("10,50", "", "abc")));
    }

    @Test
    public void formatos() {
        assertEquals("45,90", Db.paraCampo(4590));
        assertEquals("07/12/2026", Db.dataBr("2026-12-07"));
    }
}
