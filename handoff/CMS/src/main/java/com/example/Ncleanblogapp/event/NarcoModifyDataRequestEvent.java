package com.example.Ncleanblogapp.event;

import com.example.Ncleanblogapp.models.NarcoDataReqeustModify;

/** Ktoś chce zmienić swoje dane i czeka na kod. */
public record NarcoModifyDataRequestEvent(NarcoDataReqeustModify request) { }
