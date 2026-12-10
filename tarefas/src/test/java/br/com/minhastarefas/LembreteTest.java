package br.com.minhastarefas;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class LembreteTest {
    @Test
    public void texto() {
        assertEquals("Você tem 1 tarefa pendente", Lembrete.texto(1));
        assertEquals("Você tem 3 tarefas pendentes", Lembrete.texto(3));
    }
}
