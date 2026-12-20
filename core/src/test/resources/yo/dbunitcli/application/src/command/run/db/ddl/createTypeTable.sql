CREATE TABLE type_sample (
    id integer primary key
  , d date
  , t time
  , ts timestamp
  , b boolean
  , n numeric(10,3)
  , c $param.clobType$
  , bl $param.blobType$
)
