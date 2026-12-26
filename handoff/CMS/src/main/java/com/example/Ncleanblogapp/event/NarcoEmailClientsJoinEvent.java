package com.example.Ncleanblogapp.event;

import com.example.Ncleanblogapp.models.PoloNarcoMail;

/** Ktoś zapisał się do newslettera. */
public record NarcoEmailClientsJoinEvent(PoloNarcoMail request) { }
