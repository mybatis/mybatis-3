--
--    Copyright 2009-2026 the original author or authors.
--
--    Licensed under the Apache License, Version 2.0 (the "License");
--    you may not use this file except in compliance with the License.
--    You may obtain a copy of the License at
--
--       https://www.apache.org/licenses/LICENSE-2.0
--
--    Unless required by applicable law or agreed to in writing, software
--    distributed under the License is distributed on an "AS IS" BASIS,
--    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
--    See the License for the specific language governing permissions and
--    limitations under the License.
--

create table worker (
  id int,
  name varchar(10),
  blood_type int
);

insert into worker (id, name, blood_type) values
(1, 'Worker1', null),
(4, 'Worker4', 1),
(5, 'Worker5', 1),
(6, 'Worker6', 1),
(7, 'Worker7', 1);
