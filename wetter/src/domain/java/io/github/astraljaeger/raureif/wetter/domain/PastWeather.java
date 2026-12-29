package io.github.astraljaeger.raureif.wetter.domain;

/** What night, rain and snowfall were like in some span of time. */
public interface PastWeather {
    /** Calls the visitor for the parts of a span, in their order and without gaps. */
    void visit(long from, long to, Visitor visitor);

    /** Gets a part of a span in which nothing changes. */
    interface Visitor {
        void accept(long from, long to, boolean night, Falling falling);
    }
}
